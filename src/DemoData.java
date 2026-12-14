import java.time.LocalDateTime;
import java.util.*;

public final class DemoData {
    private DemoData() {}
    public static void seed(Restaurant r) {
        if (!r.products().isEmpty()) return;
        var tomato = r.addProduct("Помидоры (г)", 5000);
        var chicken = r.addProduct("Куриное филе (г)", 5000);
        var cheese = r.addProduct("Сыр (г)", 4000);
        var lettuce = r.addProduct("Салат айсберг (г)", 3000);
        var bread = r.addProduct("Хлеб (г)", 3000);
        var now = LocalDateTime.now().minusMinutes(1);
        r.receive("П-001", now, List.of(new Restaurant.Item(tomato.id(), 3000, 8)));
        r.receive("П-002", now, List.of(new Restaurant.Item(chicken.id(), 3000, 12)));
        r.receive("П-003", now, List.of(new Restaurant.Item(cheese.id(), 2000, 18)));
        r.receive("П-004", now, List.of(new Restaurant.Item(lettuce.id(), 2000, 5)));
        r.receive("П-005", now, List.of(new Restaurant.Item(bread.id(), 2000, 22)));
        var salad = r.addDish("Овощной салат", Map.of(tomato.id(),150L,lettuce.id(),100L));
        var caesar = r.addDish("Цезарь с курицей", Map.of(chicken.id(),150L,lettuce.id(),100L,cheese.id(),30L,bread.id(),40L));
        var sandwich = r.addDish("Сэндвич с курицей", Map.of(chicken.id(),100L,bread.id(),100L,tomato.id(),50L));
        var toast = r.addDish("Сырный тост", Map.of(cheese.id(),80L,bread.id(),100L));
        var bruschetta = r.addDish("Брускетта", Map.of(tomato.id(),100L,bread.id(),80L,cheese.id(),30L));
        r.order(Map.of(salad.id(),1L));
        r.order(Map.of(caesar.id(),2L));
        r.order(Map.of(sandwich.id(),1L));
        r.order(Map.of(toast.id(),1L));
        r.order(Map.of(bruschetta.id(),2L));
        // Catering menu items require quantities not currently in stock.
        r.addDish("Куриное плато на компанию", Map.of(chicken.id(),3000L));
        r.addDish("Сырное плато на банкет", Map.of(cheese.id(),2500L));
        r.addDish("Большой салат на банкет", Map.of(lettuce.id(),2500L,tomato.id(),1000L));
        r.addDish("Корзина хлеба на банкет", Map.of(bread.id(),2500L));
    }
}
