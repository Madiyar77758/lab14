import java.util.*;
import java.util.concurrent.CompletableFuture;

public class OrderProcessor {
    public static void main(String[] args) {
        OrderProcessingService service = new OrderProcessingService();

        List<Order> orders = Arrays.asList(
                new Order("ORD001", "PROD001", 2, "customer1@example.com"),
                new Order("ORD002", "PROD002", 10, "customer2@example.com"),
                new Order("ORD003", "PROD003", 5, "customer3@example.com"),
                new Order("ORD004", "PROD004", 1, "customer4@example.com"),
                new Order("ORD005", "PROD005", 3, "customer5@example.com"),
                new Order("ORD006", "PROD999", 1, "customer6@example.com"),
                new Order("ORD007", "PROD001", 100, "customer7@example.com")
        );

        try {
            CompletableFuture<List<OrderResult>> resultsFuture =
                    service.processMultipleOrders(orders);

            List<OrderResult> results = resultsFuture.join();

            printResults(results);

        } finally {
            service.shutdown();
        }
    }

    private static void printResults(List<OrderResult> results) {
        System.out.println("\n");
        System.out.println("╔══════════════════════════════════════════════════╗");
        System.out.println("║             ИТОГОВЫЕ РЕЗУЛЬТАТЫ                  ║");
        System.out.println("╚══════════════════════════════════════════════════╝");

        List<OrderResult> successful = new ArrayList<>();
        List<OrderResult> failed = new ArrayList<>();
        double totalAmount = 0;

        for (OrderResult result : results) {
            if (result.isSuccess()) {
                successful.add(result);
                totalAmount += result.getTotalAmount();
            } else {
                failed.add(result);
            }
        }

        System.out.println("\nУспешные заказы:");
        successful.forEach(r ->
                System.out.printf("  ✓ %s - %.2f₸ - %s%n",
                        r.getOrderId(), r.getTotalAmount(), r.getMessage()));

        System.out.println("\nНеуспешные заказы:");
        failed.forEach(r ->
                System.out.printf("  ✗ %s - %s%n", r.getOrderId(), r.getMessage()));

        System.out.println("\nСТАТИСТИКА:");
        System.out.printf("Всего заказов: %d%n", results.size());
        System.out.printf("Успешных: %d (%.1f%%)%n",
                successful.size(),
                (successful.size() * 100.0 / results.size()));
        System.out.printf("Неуспешных: %d (%.1f%%)%n",
                failed.size(),
                (failed.size() * 100.0 / results.size()));
        System.out.printf("Общая сумма успешных заказов: %.2f₸%n", totalAmount);
    }
}