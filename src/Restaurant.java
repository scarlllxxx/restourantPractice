import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

public final class Restaurant implements Serializable {
    private static final long serialVersionUID = 1L;
    public record Product(String id, String name, long minimum) implements Serializable {}
    public record Batch(String id, String productId, String deliveryId, long quantity, LocalDateTime expiresAt) implements Serializable {}
    public record Item(String productId, long quantity, long shelfLifeHours) implements Serializable {}
    public record Delivery(String id, String number, LocalDateTime createdAt, List<Item> items) implements Serializable {}
    public record Dish(String id, String name, Map<String, Long> recipe) implements Serializable {}
    public record Order(String id, LocalDateTime createdAt, Map<String, Long> dishes) implements Serializable {}
    public record Stock(Batch batch, long remainingHours, String status) {}
    public record Purchase(Product product, long available, long recommended) {}
    public record Offer(Dish dish, double priority, String reason) {}
    private final Map<String, Product> products = new LinkedHashMap<>();
    private final Map<String, Dish> dishes = new LinkedHashMap<>();
    private final List<Batch> batches = new ArrayList<>();
    private final List<Delivery> deliveries = new ArrayList<>();
    private final List<Order> orders = new ArrayList<>();

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
    private static String id() { return UUID.randomUUID().toString(); }
    private static boolean valid(String value) { return value != null && !value.isBlank(); }
    public synchronized Product addProduct(String name, long minimum) {
        require(valid(name) && minimum >= 0, "Invalid product");
        Product p = new Product(id(), name, minimum);
        products.put(p.id(), p);
        return p;
    }
    public synchronized Dish addDish(String name, Map<String, Long> recipe) {
        require(valid(name) && recipe != null && !recipe.isEmpty(), "Invalid dish");
        recipe.forEach((p, q) -> require(products.containsKey(p) && q != null && q > 0, "Invalid ingredient"));
        Dish d = new Dish(id(), name, Map.copyOf(recipe));
        dishes.put(d.id(), d);
        return d;
    }
    public synchronized Delivery receive(String number, LocalDateTime createdAt, List<Item> items) {
        require(valid(number) && createdAt != null && items != null && !items.isEmpty(), "Invalid delivery");
        require(deliveries.stream().noneMatch(d -> d.number().equals(number)), "Duplicate delivery number");
        require(!createdAt.isAfter(LocalDateTime.now()), "Future delivery");
        String deliveryId = id();
        List<Batch> incoming = new ArrayList<>();
        for (Item item : items) {
            require(products.containsKey(item.productId()) && item.quantity() > 0 && item.shelfLifeHours() > 0, "Invalid delivery item");
            incoming.add(new Batch(id(), item.productId(), deliveryId, item.quantity(), createdAt.plusHours(item.shelfLifeHours())));
        }
        Delivery delivery = new Delivery(deliveryId, number, createdAt, List.copyOf(items));
        batches.addAll(incoming);
        deliveries.add(delivery);
        return delivery;
    }
    private long available(String product, LocalDateTime now) {
        return batches.stream().filter(b -> b.productId().equals(product) && b.expiresAt().isAfter(now)).mapToLong(Batch::quantity).reduce(0, Math::addExact);
    }
    private boolean canCook(Dish dish, LocalDateTime now) {
        return dish.recipe().entrySet().stream().allMatch(e -> available(e.getKey(), now) >= e.getValue());
    }
    public synchronized Map<String, Long> balances() {
        var now = LocalDateTime.now();
        Map<String, Long> result = new LinkedHashMap<>();
        products.keySet().forEach(p -> result.put(p, available(p, now)));
        return result;
    }
    public synchronized Order order(Map<String, Long> requested) {
        require(requested != null && !requested.isEmpty(), "Empty order");
        var now = LocalDateTime.now();
        Map<String, Long> needed = new HashMap<>();
        requested.forEach((dishId, count) -> {
            Dish dish = dishes.get(dishId);
            require(dish != null && count != null && count > 0, "Invalid order item");
            dish.recipe().forEach((p, q) -> needed.merge(p, Math.multiplyExact(q, count), Math::addExact));
        });
        needed.forEach((p, q) -> require(available(p, now) >= q, "Insufficient ingredient: " + products.get(p).name()));
        // Plan all deductions before changing inventory; earliest expiration first.
        List<Batch> updated = new ArrayList<>(batches);
        updated.sort(Comparator.comparing(Batch::expiresAt).thenComparing(Batch::id));
        for (int i = 0; i < updated.size(); i++) {
            Batch b = updated.get(i);
            if (!b.expiresAt().isAfter(now)) continue;
            long take = Math.min(b.quantity(), needed.getOrDefault(b.productId(), 0L));
            if (take == 0) continue;
            needed.put(b.productId(), needed.get(b.productId()) - take);
            updated.set(i, new Batch(b.id(), b.productId(), b.deliveryId(), b.quantity() - take, b.expiresAt()));
        }
        Order order = new Order(id(), now, Map.copyOf(requested));
        batches.clear();
        batches.addAll(updated);
        orders.add(order);
        return order;
    }
    public synchronized List<Dish> stopList() {
        var now = LocalDateTime.now();
        return dishes.values().stream().filter(d -> !canCook(d, now)).toList();
    }
    public synchronized List<Stock> stock() {
        var now = LocalDateTime.now();
        return batches.stream().filter(b -> b.quantity() > 0).sorted(Comparator.comparing(Batch::expiresAt)).map(b -> {
            long hours = Duration.between(now, b.expiresAt()).toHours();
            String status = !b.expiresAt().isAfter(now) ? "EXPIRED" : !b.expiresAt().isAfter(now.plusHours(24)) ? "EXPIRING" : "OK";
            return new Stock(b, hours, status);
        }).toList();
    }
    public synchronized List<Purchase> purchases() {
        var now = LocalDateTime.now();
        return products.values().stream().map(p -> {
            long count = available(p.id(), now);
            return new Purchase(p, count, Math.max(0, p.minimum() - count));
        }).filter(p -> p.recommended() > 0).toList();
    }
    public synchronized List<Offer> offers() {
        var now = LocalDateTime.now();
        List<Offer> result = new ArrayList<>();
        for (Dish d : dishes.values()) {
            if (!canCook(d, now)) continue;
            double score = 0;
            List<String> reasons = new ArrayList<>();
            for (var e : d.recipe().entrySet()) {
                long remaining = e.getValue();
                for (Batch b : batches.stream().filter(b -> b.productId().equals(e.getKey()) && b.quantity() > 0 && b.expiresAt().isAfter(now)).sorted(Comparator.comparing(Batch::expiresAt)).toList()) {
                    long used = Math.min(remaining, b.quantity());
                    remaining -= used;
                    double hours = Duration.between(now, b.expiresAt()).toSeconds() / 3600.0;
                    if (hours <= 24 && used > 0) {
                        score += (1 - hours / 24) * used / e.getValue();
                        reasons.add(products.get(e.getKey()).name() + ": " + String.format(Locale.ROOT, "%.1f h", hours));
                    }
                    if (remaining == 0) break;
                }
            }
            if (score > 0) result.add(new Offer(d, score, String.join("; ", reasons)));
        }
        return result.stream().sorted(Comparator.comparingDouble(Offer::priority).reversed()).toList();
    }
    public synchronized List<Product> products() { return List.copyOf(products.values()); }
    public synchronized List<Dish> dishes() { return List.copyOf(dishes.values()); }
    public synchronized List<Delivery> deliveries() { return List.copyOf(deliveries); }
    public synchronized List<Order> orders() { return List.copyOf(orders); }
    public synchronized void save(Path path) throws IOException {
        Path target = path.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "stock-", ".tmp");
        try {
            try (var out = new ObjectOutputStream(Files.newOutputStream(temp))) { out.writeObject(this); }
            try { Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
    public static Restaurant load(Path path) throws IOException, ClassNotFoundException {
        if (!Files.exists(path)) return new Restaurant();
        // Only load the application's own trusted local data file.
        try (var in = new ObjectInputStream(Files.newInputStream(path))) { return (Restaurant) in.readObject(); }
    }
}
