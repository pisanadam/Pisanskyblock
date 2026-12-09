package dev.nexuspvp.proxy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpRequest.Builder;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;

final class BackendAvailability implements Runnable {
   private final Path providerConfig;
   private final List<String> ids;
   private final Logger logger;
   private volatile boolean closed;
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L)).followRedirects(Redirect.NEVER).build();

   void close() {
      this.closed = true;
   }

   BackendAvailability(Path config, List<String> ids, Logger logger) {
      this.providerConfig = config;
      this.ids = ids;
      this.logger = logger;
   }

   @Override
   public synchronized void run() {
      if (!this.closed) {
         try {
            Matcher match = Pattern.compile("(?m)^\\s*apiToken\\s*=\\s*\"([^\"\\r\\n]+)\"").matcher(Files.readString(this.providerConfig));
            if (!match.find()) {
               return;
            }

            String token = match.group(1);

            for (String id : this.ids) {
               if (this.closed) {
                  return;
               }

               if (id.matches("[A-Za-z0-9]{16}")) {
                  HttpResponse<String> status = this.request(id, "", token, false, null);
                  if (status.statusCode() == 200) {
                     Matcher state = Pattern.compile("\"status\"\\s*:\\s*(\\d+)").matcher(status.body());
                     if (state.find()) {
                        if (this.closed) {
                           return;
                        }

                        HttpResponse<String> action = null;
                        if (state.group(1).equals("0")) {
                           action = this.request(id, "start/", token, false, null);
                        } else if (state.group(1).equals("1")) {
                           action = this.request(id, "extend-time/", token, true, "{\"time\":180}");
                        }

                        // extend-time: sunucuda kapanma sayaci yokken exaroton 400 doner; zararsiz, loglama
                        boolean noTimer = action != null && action.statusCode() == 400 && state.group(1).equals("1");
                        if (action != null && action.statusCode() != 200 && !noTimer) {
                           this.logger.warn("Backend readiness action returned HTTP {}.", action.statusCode());
                        }
                     }
                  }
               }
            }
         } catch (Exception var81) {
            if (var81 instanceof InterruptedException) {
               Thread.currentThread().interrupt();
            }

            this.logger.warn("Backend availability check could not finish; it will retry next minute.");
         }
      }
   }

   private HttpResponse<String> request(String id, String action, String token, boolean post, String body) throws Exception {
      Builder request = HttpRequest.newBuilder(URI.create("https://api.exaroton.com/v1/servers/" + id + "/" + action))
         .timeout(Duration.ofSeconds(12L))
         .header("Authorization", "Bearer " + token)
         .header("User-Agent", "PisanPvP-BackendAvailability/1.0");
      if (post) {
         request.header("Content-Type", "application/json").POST(BodyPublishers.ofString(body));
      } else {
         request.GET();
      }

      return this.http.send(request.build(), BodyHandlers.ofString());
   }
}
