package dev.aquilacms.page;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * A logged-in admin talking to a started test site over real HTTP: the counterpart, for a running server, of the CMS's
 * MockMvc {@code AdminSession}. The client keeps the session and CSRF cookies, as a browser would.
 */
public final class AdminSession {

    private final String baseUrl;
    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

    private AdminSession(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public static AdminSession login(String baseUrl) throws IOException, InterruptedException {
        AdminSession session = new AdminSession(baseUrl);
        // Any public admin call hands out the CSRF cookie, which the login must send back as a header.
        session.get("/cms/api/admin/config");
        HttpResponse<String> response = session.post("/cms/api/admin/login",
                "{\"username\":\"admin\",\"password\":\"secret\"}");
        if (response.statusCode() != 200) {
            throw new IllegalStateException("admin login answered " + response.statusCode() + ": " + response.body());
        }
        return session;
    }

    public HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create(baseUrl + path)).GET());
    }

    /** Sends JSON, with the CSRF header the CMS demands on every unsafe request. */
    public HttpResponse<String> post(String path, String json) throws IOException, InterruptedException {
        return send(unsafe(path).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)));
    }

    public HttpResponse<String> put(String path, String json) throws IOException, InterruptedException {
        return send(unsafe(path).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json)));
    }

    public HttpResponse<String> delete(String path) throws IOException, InterruptedException {
        return send(unsafe(path).DELETE());
    }

    private HttpRequest.Builder unsafe(String path) {
        String token = cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("CMS-XSRF-TOKEN"))
                .map(c -> c.getValue())
                .findFirst().orElseThrow(() -> new IllegalStateException("no CSRF cookie"));
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).header("X-CMS-XSRF-TOKEN", token);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
