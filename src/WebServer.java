import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.io.*;

public class WebServer {
    static final Path DATA = Path.of("data", "restaurant.bin");
    static Restaurant restaurant;
    public static void main(String[] args) throws Exception {
        restaurant = Restaurant.load(DATA);
        if (restaurant.products().isEmpty()) {
            DemoData.seed(restaurant);
            restaurant.save(DATA);
        }
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8080), 0);
        server.createContext("/", WebServer::handle);
        server.start();
        System.out.println("http://localhost:8080");
    }
    static void send(HttpExchange e, int status, String type, byte[] bytes) throws IOException {
        e.getResponseHeaders().set("Content-Type", type);
        e.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        e.sendResponseHeaders(status, bytes.length);
        try (var out = e.getResponseBody()) { out.write(bytes); }
    }
    static void json(HttpExchange e, int status, Object value) throws IOException {
        send(e, status, "application/json; charset=utf-8", encode(value).getBytes(StandardCharsets.UTF_8));
    }
    static String encode(Object o) {
        if (o == null) return "null";
        if (o instanceof Number || o instanceof Boolean) return o.toString();
        if (o instanceof Map<?,?> m) {
            var j = new StringJoiner(",", "{", "}");
            m.forEach((k,v) -> j.add(encode(k.toString()) + ":" + encode(v)));
            return j.toString();
        }
        if (o instanceof Iterable<?> list) {
            var j = new StringJoiner(",", "[", "]");
            for (Object item : list) j.add(encode(item));
            return j.toString();
        }
        if (o.getClass().isRecord()) {
            Map<String,Object> fields = new LinkedHashMap<>();
            try {
                for (var c : o.getClass().getRecordComponents()) fields.put(c.getName(), c.getAccessor().invoke(o));
            } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
            return encode(fields);
        }
        var s = new StringBuilder("\"");
        for (char c : o.toString().toCharArray()) {
            if (c == '"' || c == '\\') s.append('\\').append(c);
            else if (c < 32) s.append(String.format("\\u%04x", (int)c));
            else s.append(c);
        }
        return s.append('"').toString();
    }
    static Map<String,List<String>> form(HttpExchange e) throws IOException {
        byte[] bytes = e.getRequestBody().readNBytes(65537);
        if (bytes.length > 65536) throw new IllegalArgumentException("Request too large");
        Map<String,List<String>> result = new HashMap<>();
        for (String part : new String(bytes, StandardCharsets.UTF_8).split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2) result.computeIfAbsent(URLDecoder.decode(pair[0], StandardCharsets.UTF_8), k -> new ArrayList<>()).add(URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        return result;
    }
    static String first(Map<String,List<String>> f, String k) {
        return f.getOrDefault(k, List.of("")).getFirst();
    }
    static Map<String,Long> quantities(Map<String,List<String>> f) {
        Map<String,Long> result = new LinkedHashMap<>();
        var ids = f.getOrDefault("id", List.of());
        var qty = f.getOrDefault("qty", List.of());
        if (ids.size() != qty.size()) throw new IllegalArgumentException("Invalid rows");
        for (int i=0;i<ids.size();i++) {
            long q = Long.parseLong(qty.get(i));
            if (q <= 0) throw new IllegalArgumentException("Quantity must be positive");
            result.merge(ids.get(i), q, Math::addExact);
        }
        return result;
    }
    static synchronized void handle(HttpExchange e) throws IOException {
        try {
            String path = e.getRequestURI().getPath();
            String method = e.getRequestMethod();
            if (method.equals("GET") && path.equals("/api/state")) {
                json(e, 200, Map.of("products",restaurant.products(),"dishes",restaurant.dishes(),"balances",restaurant.balances(),"stock",restaurant.stock(),"deliveries",restaurant.deliveries(),"orders",restaurant.orders(),"stopList",restaurant.stopList(),"purchases",restaurant.purchases(),"offers",restaurant.offers()));
            } else if (method.equals("POST") && path.startsWith("/api/")) {
                if (!e.getRequestHeaders().getFirst("Content-Type").startsWith("application/x-www-form-urlencoded")) throw new IllegalArgumentException("Invalid content type");
                var f = form(e);
                switch(path) {
                    case "/api/product" -> restaurant.addProduct(first(f,"name"),Long.parseLong(first(f,"minimum")));
                    case "/api/dish" -> restaurant.addDish(first(f,"name"),quantities(f));
                    case "/api/order" -> restaurant.order(quantities(f));
                    case "/api/delivery" -> {
                        var ids = f.getOrDefault("id",List.of());
                        var qty = f.getOrDefault("qty",List.of());
                        var hours = f.getOrDefault("hours",List.of());
                        if(ids.size()!=qty.size() || ids.size()!=hours.size()) throw new IllegalArgumentException("Invalid rows");
                        List<Restaurant.Item> items = new ArrayList<>();
                        for(int i=0;i<ids.size();i++) items.add(new Restaurant.Item(ids.get(i),Long.parseLong(qty.get(i)),Long.parseLong(hours.get(i))));
                        restaurant.receive(first(f,"number"),LocalDateTime.now(),items);
                    }
                    default -> { json(e,404,Map.of("error","Not found")); return; }
                }
                restaurant.save(DATA);
                json(e,200,Map.of("ok",true));
            } else if(method.equals("GET") && Set.of("/","/style.css","/app.js").contains(path)) {
                String file = path.equals("/") ? "index.html" : path.substring(1);
                String type = file.endsWith(".css") ? "text/css" : file.endsWith(".js") ? "text/javascript" : "text/html";
                send(e,200,type+"; charset=utf-8",Files.readAllBytes(Path.of("frontend",file)));
            } else json(e,404,Map.of("error","Not found"));
        } catch (IllegalArgumentException | ArithmeticException ex) {
            json(e,400,Map.of("error",Objects.toString(ex.getMessage(),"Invalid input")));
        } catch(Exception ex) {
            ex.printStackTrace();
            json(e,500,Map.of("error","Server error"));
        } finally { e.close(); }
    }
}
