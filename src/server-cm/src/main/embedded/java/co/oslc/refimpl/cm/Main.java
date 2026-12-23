package co.oslc.refimpl.cm;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.jasper.servlet.JasperInitializer;
import org.apache.tomcat.JarScanner;
import org.apache.tomcat.util.scan.StandardJarScanFilter;
import org.apache.tomcat.util.scan.StandardJarScanner;
import org.eclipse.jetty.ee10.webapp.WebAppContext;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.util.VirtualThreads;
import org.eclipse.jetty.util.resource.Resource;
import org.eclipse.jetty.util.resource.ResourceFactory;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import org.eclipse.jetty.util.thread.VirtualThreadPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Embedded Jetty 12 entry point that boots the standard webapp descriptor and JSP/static assets from
 * the application JAR (or compiled classes directory) without diverging from the WAR layout.
 */
public final class Main {
    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    private static final int DEFAULT_PORT = 8080;
    private static final int DEFAULT_MIN_THREADS = 8;
    private static final int DEFAULT_MAX_THREADS = 64;
    private static final int DEFAULT_RESERVED_THREADS = -1;
    private static final int DEFAULT_VIRTUAL_MAX_CONCURRENT_TASKS = 500;

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        int port = getIntEnv("PORT", DEFAULT_PORT);

        QueuedThreadPool threadPool = createThreadPool();
        Server server = new Server(threadPool);
        ServerConnector connector = new ServerConnector(server);
        connector.setPort(port);
        server.addConnector(connector);
        server.setStopAtShutdown(true);

        WebAppContext context = createWebAppContext();
        server.setHandler(context);

        try {
            server.start();
            logger.info("Server started on port {}", port);
            server.join();
        } catch (Exception e) {
            logger.error("Error starting server", e);
            System.exit(1);
        }
    }

    private static WebAppContext createWebAppContext() throws Exception {
        WebAppContext context = new WebAppContext();
        context.setContextPath("/");
        context.setParentLoaderPriority(true);
        context.setExtractWAR(false);
        context.setThrowUnavailableOnStartupException(true);

        URI codeSource = Main.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI();
        Path codeSourcePath = Path.of(codeSource);

        ResourceFactory resources = ResourceFactory.of(context);
        Resource applicationRoot = Files.isDirectory(codeSourcePath)
                ? resources.newResource(codeSource)
                : resources.newJarFileResource(codeSource);
        Resource webappRoot = applicationRoot.resolve("webapp/");
        if (webappRoot == null || !webappRoot.exists() || !webappRoot.isDirectory()) {
            throw new IllegalStateException("Webapp resources not found under: " + codeSource);
        }

        context.setBaseResource(webappRoot);
        configureJspTldScanning(context, codeSourcePath);
        // Use JasperInitializer directly so TldScanner delegates to our filtered StandardJarScanner
        // rather than MetaInfConfiguration's empty org.eclipse.jetty.tlds attribute.
        context.addServletContainerInitializer(new JasperInitializer());
        return context;
    }

    private static void configureJspTldScanning(WebAppContext context, Path codeSourcePath) {
        StandardJarScanner jarScanner = new StandardJarScanner();
        StandardJarScanFilter jarScanFilter = new StandardJarScanFilter();
        // When launched via "java -jar", StandardJarScanner discovers lib/*.jar entries from the
        // main JAR manifest only if the main JAR itself passes the TLD scan filter.
        String tldScan = "jakarta.servlet.jsp.jstl-*.jar";
        if (!Files.isDirectory(codeSourcePath)) {
            tldScan = codeSourcePath.getFileName() + "," + tldScan;
        }
        jarScanFilter.setDefaultTldScan(false);
        jarScanFilter.setTldScan(tldScan);
        jarScanner.setJarScanFilter(jarScanFilter);
        context.setAttribute(JarScanner.class.getName(), jarScanner);
    }

    private static QueuedThreadPool createThreadPool() {
        QueuedThreadPool threadPool = new QueuedThreadPool();
        threadPool.setName(System.getenv().getOrDefault("JETTY_THREAD_POOL_NAME", "qtp"));
        threadPool.setMinThreads(getIntEnv("JETTY_MIN_THREADS", DEFAULT_MIN_THREADS));
        threadPool.setMaxThreads(getIntEnv("JETTY_MAX_THREADS", DEFAULT_MAX_THREADS));
        threadPool.setReservedThreads(getIntEnv("JETTY_RESERVED_THREADS", DEFAULT_RESERVED_THREADS));

        if (getBooleanEnv("JETTY_VIRTUAL_THREADS", true)) {
            if (VirtualThreads.areSupported()) {
                VirtualThreadPool virtualThreadPool = new VirtualThreadPool();
                virtualThreadPool.setName(System.getenv().getOrDefault(
                        "JETTY_VIRTUAL_THREAD_NAME", "qtp-virtual-"));
                virtualThreadPool.setMaxConcurrentTasks(getIntEnv(
                        "JETTY_VIRTUAL_MAX_CONCURRENT_TASKS", DEFAULT_VIRTUAL_MAX_CONCURRENT_TASKS));
                virtualThreadPool.setTracking(getBooleanEnv("JETTY_VIRTUAL_TRACKING", false));
                threadPool.setVirtualThreadsExecutor(virtualThreadPool);
                logger.info("Jetty virtual threads enabled for application tasks");
            } else {
                logger.warn("Virtual threads requested but unavailable on this Java runtime; using platform threads");
            }
        }

        return threadPool;
    }

    private static int getIntEnv(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            logger.warn("Ignoring invalid integer value for {}: {}", name, value);
            return defaultValue;
        }
    }

    private static boolean getBooleanEnv(String name, boolean defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : Boolean.parseBoolean(value);
    }
}
