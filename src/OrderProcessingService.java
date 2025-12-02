import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

public class OrderProcessingService {
    private ExecutorService executor;
    private Map<String, Product> inventory;
    private Random random;

    public OrderProcessingService() {
        this.executor = Executors.newFixedThreadPool(10);
        this.inventory = initializeInventory();
        this.random = new Random();
    }

    private Map<String, Product> initializeInventory() {
        Map<String, Product> inv = new HashMap<>();
        inv.put("PROD001", new Product("PROD001", "Ноутбук", 150000.0, 10));
        inv.put("PROD002", new Product("PROD002", "Мышь", 3500.0, 50));
        inv.put("PROD003", new Product("PROD003", "Клавиатура", 8500.0, 30));
        inv.put("PROD004", new Product("PROD004", "Монитор", 85000.0, 15));
        inv.put("PROD005", new Product("PROD005", "Наушники", 12000.0, 25));
        return inv;
    }

    public CompletableFuture<Product> checkProductAvailability(Order order) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                System.out.printf("[%s] Проверка наличия товара...%n", order.getOrderId());
                Thread.sleep(1000);

                Product product = inventory.get(order.getProductId());
                if (product == null) {
                    throw new RuntimeException("Товар " + order.getProductId() + " не найден");
                }

                if (product.getStockQuantity() < order.getQuantity()) {
                    throw new RuntimeException("Недостаточно товара на складе. Доступно: " +
                            product.getStockQuantity() + ", требуется: " + order.getQuantity());
                }

                System.out.printf("[%s] Товар найден: %s%n", order.getOrderId(), product);
                return product;

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Прервано");
            }
        }, executor);
    }

    public CompletableFuture<Double> calculatePrice(Order order, Product product) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                System.out.printf("[%s] Расчет стоимости...%n", order.getOrderId());
                Thread.sleep(500);

                double basePrice = product.getPrice() * order.getQuantity();
                double discount = order.getQuantity() > 5 ? 0.10 : 0.0;
                double priceAfterDiscount = basePrice * (1 - discount);
                double tax = 0.12;
                double finalPrice = priceAfterDiscount * (1 + tax);

                System.out.printf("[%s] Стоимость с учетом налога: %.2f₸%n", order.getOrderId(), finalPrice);
                return finalPrice;

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Прервано");
            }
        }, executor);
    }

    public CompletableFuture<Boolean> processPayment(Order order, double amount) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                System.out.printf("[%s] Обработка платежа на сумму %.2f₸...%n",
                        order.getOrderId(), amount);
                Thread.sleep(2000);

                if (random.nextInt(100) < 10) {
                    throw new RuntimeException("Payment failed");
                }

                System.out.printf("[%s] Платеж успешен%n", order.getOrderId());
                return true;

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Прервано");
            }
        }, executor);
    }

    public CompletableFuture<Void> reserveProduct(Order order, Product product) {
        return CompletableFuture.runAsync(() -> {
            try {
                System.out.printf("[%s] Резервирование товара %s...%n",
                        order.getOrderId(), product.getName());
                Thread.sleep(800);

                int newStock = product.getStockQuantity() - order.getQuantity();
                product.setStockQuantity(newStock);

                System.out.printf("[%s] Товар зарезервирован. Остаток: %d%n",
                        order.getOrderId(), newStock);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Прервано");
            }
        }, executor);
    }

    public CompletableFuture<Void> sendNotification(Order order, boolean success, double amount) {
        return CompletableFuture.runAsync(() -> {
            try {
                System.out.printf("[%s] Отправка уведомления на %s...%n",
                        order.getOrderId(), order.getCustomerEmail());
                Thread.sleep(1000);

                if (success) {
                    System.out.printf("[%s] Уведомление отправлено: Заказ успешно оформлен на сумму %.2f₸%n",
                            order.getOrderId(), amount);
                } else {
                    System.out.printf("[%s] Уведомление отправлено: Заказ не удалось обработать%n",
                            order.getOrderId());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Прервано");
            }
        }, executor);
    }

    public CompletableFuture<OrderResult> processOrder(Order order) {
        System.out.printf("%n=== Начало обработки заказа %s ===%n", order.getOrderId());
        long startTime = System.currentTimeMillis();

        return checkProductAvailability(order)
                .thenCompose(product -> {
                    CompletableFuture<Double> priceFuture = calculatePrice(order, product);
                    CompletableFuture<Boolean> paymentFuture = priceFuture
                            .thenCompose(price -> processPayment(order, price));
                    CompletableFuture<Void> reserveFuture = paymentFuture
                            .thenCompose(paymentSuccess -> {
                                if (paymentSuccess) {
                                    return reserveProduct(order, product);
                                } else {
                                    return CompletableFuture.runAsync(() -> {});
                                }
                            });

                    return priceFuture.thenCombine(reserveFuture, (price, v) -> price);
                })
                .thenCompose(finalPrice ->
                        sendNotification(order, true, finalPrice)
                                .thenApply(v -> new OrderResult(
                                        order.getOrderId(),
                                        true,
                                        "Заказ успешно обработан",
                                        finalPrice
                                ))
                )
                .orTimeout(10, TimeUnit.SECONDS)
                .handle((result, ex) -> {
                    if (ex != null) {
                        String errorMessage = ex.getCause() != null ?
                                ex.getCause().getMessage() : ex.getMessage();
                        return new OrderResult(
                                order.getOrderId(),
                                false,
                                "Ошибка: " + errorMessage,
                                0.0
                        );
                    }
                    return result;
                })
                .whenComplete((result, ex) -> {
                    long duration = System.currentTimeMillis() - startTime;
                    if (ex == null && result.isSuccess()) {
                        System.out.printf("[%s] ✓ Заказ успешно обработан за %d мс%n",
                                order.getOrderId(), duration);
                    } else {
                        System.out.printf("[%s] ✗ Ошибка обработки: %s%n",
                                order.getOrderId(),
                                result != null ? result.getMessage() : "Неизвестная ошибка");
                    }
                });
    }

    public CompletableFuture<List<OrderResult>> processMultipleOrders(List<Order> orders) {
        System.out.println("\n┌─────────────────────────────────────────────────────┐");
        System.out.println("│      ПАРАЛЛЕЛЬНАЯ ОБРАБОТКА ЗАКАЗОВ                 │");
        System.out.println("└─────────────────────────────────────────────────────┘");

        long startTime = System.currentTimeMillis();

        List<CompletableFuture<OrderResult>> futures = orders.stream()
                .map(order -> processOrder(order))
                .collect(Collectors.toList());

        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenApply(v -> futures.stream()
                        .map(CompletableFuture::join)
                        .collect(Collectors.toList()))
                .whenComplete((results, ex) -> {
                    long totalDuration = System.currentTimeMillis() - startTime;
                    System.out.printf("%nОбщее время обработки всех заказов: %d мс%n", totalDuration);
                });
    }

    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}