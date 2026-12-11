import java.nio.file.*;
import java.time.*;
import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        Path path = Path.of("data", "restaurant.bin");
        Restaurant r = Restaurant.load(path);
        if (r.products().isEmpty()) {
            var p = r.addProduct("Tomatoes (g)", 2000);
            var d = r.addDish("Salad", Map.of(p.id(), 200L));
            r.receive("DEMO-1", LocalDateTime.now(), List.of(new Restaurant.Item(p.id(), 1000, 12)));
            r.order(Map.of(d.id(), 1L));
            r.save(path);
        }
        System.out.println("Balances: " + r.balances());
        System.out.println("Stock: " + r.stock());
        System.out.println("Stop list: " + r.stopList());
        System.out.println("Purchases: " + r.purchases());
        System.out.println("Hot offers: " + r.offers());
    }
}
