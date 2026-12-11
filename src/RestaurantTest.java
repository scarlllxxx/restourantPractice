import java.time.*;
import java.util.*;
import java.nio.file.*;

public class RestaurantTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        var r = new Restaurant();
        var p = r.addProduct("Tomatoes", 10);
        var d = r.addDish("Salad", Map.of(p.id(), 4L));
        var now = LocalDateTime.now();
        r.receive("1", now, List.of(new Restaurant.Item(p.id(), 3, 10)));
        r.receive("2", now, List.of(new Restaurant.Item(p.id(), 5, 48)));
        r.receive("3", now.minusHours(5), List.of(new Restaurant.Item(p.id(), 100, 1)));
        check(r.balances().get(p.id()) == 8);
        check(!r.offers().isEmpty());
        try { r.order(Map.of(d.id(), 3L)); throw new AssertionError(); }
        catch (IllegalArgumentException expected) {}
        check(r.balances().get(p.id()) == 8);
        r.order(Map.of(d.id(), 1L));
        check(r.balances().get(p.id()) == 4);
        check(r.stock().stream().noneMatch(s -> s.batch().deliveryId().equals(r.deliveries().getFirst().id())));
        r.order(Map.of(d.id(), 1L));
        check(r.stopList().contains(d));
        check(r.purchases().getFirst().recommended() == 10);
        Path dir = Files.createTempDirectory("restaurant-test");
        Path file = dir.resolve("stock.bin");
        try {
            r.save(file);
            check(Restaurant.load(file).stopList().contains(d));
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(dir); }
        System.out.println("All tests passed");
    }
}
