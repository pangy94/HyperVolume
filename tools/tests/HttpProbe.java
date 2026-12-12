import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Quick reachability check for the Maven repos the Gradle build needs. */
public final class HttpProbe {
    public static void main(String[] args) throws Exception {
        String[] urls = {
                "https://dl.google.com/android/maven2/com/android/tools/build/gradle/9.5.3/gradle-9.5.3.pom",
                "https://repo1.maven.org/maven2/io/github/libxposed/api/102.0.0/api-102.0.0.pom",
        };
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        for (String url : urls) {
            long t0 = System.currentTimeMillis();
            try {
                HttpResponse<String> resp = client.send(
                        HttpRequest.newBuilder(URI.create(url))
                                .timeout(Duration.ofSeconds(20)).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                System.out.println(resp.statusCode() + " " + url + " ("
                        + (System.currentTimeMillis() - t0) + " ms)");
            } catch (IOException | InterruptedException e) {
                System.out.println("ERR " + url + " -> " + e);
            }
        }
    }
}
