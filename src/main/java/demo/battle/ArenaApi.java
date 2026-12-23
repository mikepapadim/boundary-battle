package demo.battle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@Path("/api")
public class ArenaApi {

    public record Server(String version, int java, long pid, long startMillis, long gpuMillis, boolean aotCache) {
    }

    private static volatile long startMillis;

    @Inject
    Arena arena;

    @ConfigProperty(name = "quarkus.http.port")
    int port;

    void started(@Observes StartupEvent event) {
        startMillis = Start.millis();
        var log = Logger.getLogger("Quarkus");
        log.infof("Quarkus %s is running on Java %d, started in %d ms", server().version(), server().java(), startMillis);
        log.infof("open http://localhost:%d", port);
    }

    @GET
    @Path("/server")
    public Server server() {
        return new Server(Quarkus.class.getPackage().getImplementationVersion(), Runtime.version().feature(), ProcessHandle.current().pid(), startMillis, arena.gpuMillis(), Start.AOT_CACHE);
    }

    @GET
    @Path("/status")
    public Arena.Status status() {
        return arena.status();
    }

    public record Fighter(String name, String idea) {
    }

    /** In the order of their numbers; the network is the last. */
    @GET
    @Path("/fighters")
    public List<Fighter> fighters() {
        return Stream.concat(Fighters.ALL.stream().map(entry -> new Fighter(entry.name(), entry.idea())), Stream.of(new Fighter(Network.names().get(0), Network.names().get(1)))).toList();
    }

    /** The code that the page shows. */
    @GET
    @Path("/code")
    public Map<String, String> code() throws IOException {
        return Map.of("fighters", source("Fighters", "fighters"), "network", source("Network", "network"));
    }

    /** The part of a source file between two marks. */
    private static String source(String file, String part) throws IOException {
        try (var in = ArenaApi.class.getResourceAsStream("/code/" + file + ".java")) {
            String source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            source = source.substring(source.indexOf('\n', source.indexOf("// tag::" + part)) + 1, source.indexOf("// end::" + part));
            return source.stripTrailing().stripIndent();
        }
    }
}
