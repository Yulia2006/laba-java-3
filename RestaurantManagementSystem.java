import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

class Order {
    private static final AtomicInteger idCounter = new AtomicInteger(1);
    private final int id;
    private final String customerName;
    private final String dish;
    private final long orderTime;
    private long cookingStartTime;
    private long cookingEndTime;
    private String status;
    private final String waiterName;

    public Order(String customerName, String dish, String waiterName) {
        this.id = idCounter.getAndIncrement();
        this.customerName = customerName;
        this.dish = dish;
        this.waiterName = waiterName;
        this.orderTime = System.currentTimeMillis();
        this.status = "Создан";
    }

    public int getId() { return id; }
    public String getCustomerName() { return customerName; }
    public String getDish() { return dish; }
    public String getWaiterName() { return waiterName; }
    public String getStatus() { return status; }

    public void setCookingStartTime(long time) {
        this.cookingStartTime = time;
        this.status = "Готовится";
    }

    public void setCookingEndTime(long time) {
        this.cookingEndTime = time;
        this.status = "Готово";
    }

    public long getCookingTime() {
        return cookingEndTime - cookingStartTime;
    }

    public long getTotalTime() {
        return cookingEndTime - orderTime;
    }

    public String toString() {
        return String.format("Заказ #%d: %s для %s (официант: %s, статус: %s)",
                id, dish, customerName, waiterName, status);
    }
}

// Класс официанта (работает в отдельном потоке)
class Waiter implements Runnable {
    private final String name;
    private final BlockingQueue<Order> kitchenQueue;
    private final ConcurrentLinkedQueue<Order> completedOrders;
    private volatile boolean isWorking = true;
    private final List<String> menu;
    private final AtomicInteger servedCustomers = new AtomicInteger(0);
    private static final String[] CUSTOMER_NAMES = {
            "Алексей", "Мария", "Иван", "Ольга", "Дмитрий",
            "Екатерина", "Сергей", "Анна", "Павел", "Наталья"
    };

    public Waiter(String name, BlockingQueue<Order> kitchenQueue,
                  ConcurrentLinkedQueue<Order> completedOrders, List<String> menu) {
        this.name = name;
        this.kitchenQueue = kitchenQueue;
        this.completedOrders = completedOrders;
        this.menu = menu;
    }

    public void stop() {
        isWorking = false;
    }

    public int getServedCount() {
        return servedCustomers.get();
    }

    public String getWaiterName() {
        return name;
    }

    private void takeOrder() throws InterruptedException {
        // Симулируем время принятия заказа
        Thread.sleep(new Random().nextInt(500) + 300);

        // Выбираем случайного клиента и блюдо
        String customer = CUSTOMER_NAMES[new Random().nextInt(CUSTOMER_NAMES.length)];
        String dish = menu.get(new Random().nextInt(menu.size()));

        Order order = new Order(customer, dish, name);
        System.out.printf("%s принял заказ: %s%n", name, order);

        // Помещаем заказ в очередь кухни
        kitchenQueue.put(order);
        System.out.printf("%s передал заказ #%d на кухню (в очереди: %d)%n",
                name, order.getId(), kitchenQueue.size());

        // Ждём готовности заказа
        waitForOrder(order);
    }

    private void waitForOrder(Order order) throws InterruptedException {
        // Официант может выполнять другие задачи, периодически проверяя готовность
        while (isWorking) {
            Thread.sleep(200);

            // Проверяем, готов ли заказ
            if (completedOrders.remove(order)) {
                servedCustomers.incrementAndGet();
                System.out.printf("%s отнёс заказ #%d клиенту %s (время приготовления: %dмс)%n",
                        name, order.getId(), order.getCustomerName(), order.getCookingTime());
                return;
            }
        }
    }

    public void run() {
        System.out.printf("%s начал работу%n", name);
        try {
            while (isWorking && !Thread.currentThread().isInterrupted()) {
                takeOrder();

                Thread.sleep(new Random().nextInt(1000) + 500);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        System.out.printf("%s завершил работу. Обслужено клиентов: %d%n",
                name, servedCustomers.get());
    }
}


class Chef implements Runnable {
    private final String name;
    private final Order order;
    private final ConcurrentLinkedQueue<Order> completedOrders;

    // COOKING_TIMES public static чтобы иметь доступ из других классов
    public static final Map<String, Integer> COOKING_TIMES = new HashMap<>();

    static {

        COOKING_TIMES.put("Пицца Маргарита", 3000);
        COOKING_TIMES.put("Паста Карбонара", 2500);
        COOKING_TIMES.put("Стейк Рибай", 4000);
        COOKING_TIMES.put("Салат Цезарь", 1500);
        COOKING_TIMES.put("Суп Том Ям", 2000);
        COOKING_TIMES.put("Бургер", 1800);
        COOKING_TIMES.put("Суши сет", 3200);
        COOKING_TIMES.put("Десерт Тирамису", 1200);
        COOKING_TIMES.put("Греческий салат", 1000);
        COOKING_TIMES.put("Лазанья", 2800);
        COOKING_TIMES.put("Рыба на гриле", 2200);
        COOKING_TIMES.put("Крем-брюле", 1300);
    }

    public Chef(String name, Order order, ConcurrentLinkedQueue<Order> completedOrders) {
        this.name = name;
        this.order = order;
        this.completedOrders = completedOrders;
    }

    public void run() {
        order.setCookingStartTime(System.currentTimeMillis());
        System.out.printf("%s начал готовить %s (заказ #%d)%n",
                name, order.getDish(), order.getId());

        try {

            int cookingTime = COOKING_TIMES.getOrDefault(order.getDish(), 2000);
            Thread.sleep(cookingTime + new Random().nextInt(1000));

            order.setCookingEndTime(System.currentTimeMillis());
            completedOrders.add(order);

            System.out.printf("%s приготовил %s (заказ #%d, время: %dмс)%n",
                    name, order.getDish(), order.getId(), order.getCookingTime());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}


public class RestaurantManagementSystem {
    private final BlockingQueue<Order> kitchenQueue;
    private final ConcurrentLinkedQueue<Order> completedOrders;
    private final ExecutorService kitchen;
    private final List<Waiter> waiters;
    private final List<String> menu;
    private volatile boolean isRunning = false;
    private Thread restaurantThread;
    private final List<String> chefNames;
    private int totalOrdersServed = 0;
    private final Scanner scanner;

    public RestaurantManagementSystem() {
        this.kitchenQueue = new LinkedBlockingQueue<>(50); // Максимум 50 заказов в очереди
        this.completedOrders = new ConcurrentLinkedQueue<>();
        this.kitchen = Executors.newFixedThreadPool(4); // 4 повара
        this.waiters = new ArrayList<>();
        this.chefNames = Arrays.asList("Шеф Андрей", "Повар Михаил", "Повар Елена", "Повар Алексей");
        this.scanner = new Scanner(System.in);


        this.menu = Arrays.asList(
                "Пицца Маргарита",
                "Паста Карбонара",
                "Стейк Рибай",
                "Салат Цезарь",
                "Суп Том Ям",
                "Бургер",
                "Суши сет",
                "Десерт Тирамису",
                "Греческий салат",
                "Лазанья",
                "Рыба на гриле",
                "Крем-брюле"
        );
    }

    public void start() {
        if (isRunning) {
            System.out.println("Ресторан уже работает!");
            return;
        }

        isRunning = true;


        String[] waiterNames = {"Официант Игорь", "Официант Светлана", "Официант Виктор", "Официант Анна"};
        for (String name : waiterNames) {
            Waiter waiter = new Waiter(name, kitchenQueue, completedOrders, menu);
            waiters.add(waiter);
            new Thread(waiter, name + "_Thread").start();
        }


        restaurantThread = new Thread(() -> {  // Создание потока для кухонного диспетчера
            System.out.println("Ресторан открыт! Кухня начала работу.");

            while (isRunning && !Thread.currentThread().isInterrupted()) {
                try {
                    // ключевая конструкция для корректного завершения
                    Order order = kitchenQueue.poll(100, TimeUnit.MILLISECONDS);
                    // выбор случайного повара из списка
                    if (order != null) {

                        String chefName = chefNames.get(new Random().nextInt(chefNames.size()));
                        Chef chef = new Chef(chefName, order, completedOrders);
                        kitchen.submit(chef);
                        totalOrdersServed++;
                    }


                    Thread.sleep(100);

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "Kitchen_Dispatcher_Thread");

        restaurantThread.start();
        System.out.println("Ресторан начал работу с " + waiters.size() + " официантами и " +
                chefNames.size() + " поварами");
    }

    public void stop() {
        isRunning = false;


        System.out.println("\nЗавершение работы официантов...");
        for (Waiter waiter : waiters) {
            waiter.stop();
        }


        System.out.println("Завершение работы кухни...");
        kitchen.shutdown();
        try {
            if (!kitchen.awaitTermination(5, TimeUnit.SECONDS)) {
                kitchen.shutdownNow();
            }
        } catch (InterruptedException e) {
            kitchen.shutdownNow();
            Thread.currentThread().interrupt();
        }

        if (restaurantThread != null && restaurantThread.isAlive()) {
            restaurantThread.interrupt();
        }

        System.out.println("Ресторан закрыт!");
        printStatistics();
    }

    public void printStatistics() {
        System.out.println("\n СТАТИСТИКА РАБОТЫ РЕСТОРАНА");
        System.out.println("Всего обслужено заказов: " + totalOrdersServed);
        System.out.println("Текущая очередь на кухне: " + kitchenQueue.size());
        System.out.println("Готовых заказов на выдаче: " + completedOrders.size());

        System.out.println("\nСтатистика официантов:");
        int totalServed = 0;
        for (Waiter waiter : waiters) {
            int served = waiter.getServedCount();
            totalServed += served;
            System.out.printf("  %s: %d клиентов%n", waiter.getWaiterName(), served);
        }
        System.out.println("Всего обслужено клиентов: " + totalServed);

        System.out.println("\nАктивные повара: " + chefNames);
    }

    public void printMenu() {
        System.out.println("\n МЕНЮ РЕСТОРАНА 'YULIA' ");
        System.out.println("№  Блюдо                     Время приготовления ");

        for (int i = 0; i < menu.size(); i++) {
            String dish = menu.get(i);
            Integer time = Chef.COOKING_TIMES.get(dish); // Теперь работает!
            int timeMs = time != null ? time : 2000;
            System.out.printf("│ %-2d │ %-20s │ %-10d мс      │%n",
                    i + 1, dish, timeMs);
        }

    }

    public void printCurrentStatus() {
        System.out.println("\n ТЕКУЩИЙ СТАТУС РЕСТОРАНА ");
        System.out.println("Статус: " + (isRunning ? "РАБОТАЕТ" : "ЗАКРЫТ"));
        System.out.println("Очередь на кухне: " + kitchenQueue.size() + " заказов");
        System.out.println("Готовые заказы: " + completedOrders.size());
        System.out.println("Активные официанты: " + waiters.size());
        System.out.println("Работает поваров: " + chefNames.size());

        if (!kitchenQueue.isEmpty()) {
            System.out.println("\nЗаказы в очереди на кухне:");
            kitchenQueue.forEach(order ->
                    System.out.println("  " + order));
        }

        if (!completedOrders.isEmpty()) {
            System.out.println("\nГотовые заказы:");
            completedOrders.forEach(order ->
                    System.out.println("  " + order));
        }
    }

    public void addNewDish() {
        System.out.print("\nВведите название нового блюда: ");
        scanner.nextLine(); // Очистка буфера
        String dishName = scanner.nextLine();

        System.out.print("Введите время приготовления (в миллисекундах): ");
        int cookingTime = scanner.nextInt();

        menu.add(dishName);
        Chef.COOKING_TIMES.put(dishName, cookingTime); // Теперь работает!

        System.out.println("Блюдо '" + dishName + "' добавлено в меню!");
    }

    public void showDetailedInfo() {
        System.out.println("\n ДЕТАЛЬНАЯ ИНФОРМАЦИЯ ");
        System.out.println("Размер очереди кухни: " + kitchenQueue.size() + "/50");
        System.out.println("Загрузка кухни: " + (kitchenQueue.size() * 100 / 50) + "%");
        System.out.println("Всего потоков поваров: 4");
        System.out.println("Меню содержит: " + menu.size() + " блюд");

        // Информация о системе
        System.out.println("\nИнформация о системе:");
        System.out.println("Доступные процессоры: " + Runtime.getRuntime().availableProcessors());
        System.out.println("Используемая память: " +
                (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024 / 1024 + " MB");
    }


    public void runDemoMode() throws InterruptedException {
        System.out.println("\n ДЕМОНСТРАЦИОННЫЙ РЕЖИМ ");
        System.out.println("Ресторан будет работать 1 минуту...");

        start();
        Thread.sleep(60000); // 1 минута
        stop();

        System.out.println("Демонстрационный режим завершён!");
    }


    public void showMainMenu() {
        boolean exit = false;

        System.out.println("СИСТЕМА УПРАВЛЕНИЯ РЕСТОРАНОМ ");

        while (!exit) {
            System.out.println("\n ГЛАВНОЕ МЕНЮ ");
            System.out.println("1. Показать меню ресторана");
            System.out.println("2. Запустить работу ресторана");
            System.out.println("3. Остановить работу ресторана");
            System.out.println("4. Показать текущий статус");
            System.out.println("5. Добавить новое блюдо в меню");
            System.out.println("6. Запустить демо-режим (1 минута)");
            System.out.println("7. Детальная информация");
            System.out.println("8. Тест производительности");
            System.out.println("0. Выход");
            System.out.print("Выберите действие: ");

            try {
                int choice = scanner.nextInt();

                switch (choice) {
                    case 1:
                        printMenu();
                        break;

                    case 2:
                        start();
                        System.out.println(" Ресторан запущен. Работает в фоновом режиме...");
                        break;

                    case 3:
                        stop();
                        break;

                    case 4:
                        printCurrentStatus();
                        break;

                    case 5:
                        addNewDish();
                        break;

                    case 6:
                        runDemoMode();
                        break;

                    case 7:
                        showDetailedInfo();
                        break;

                    case 8:
                        runPerformanceTest();
                        break;

                    case 0:
                        exit = true;
                        if (isRunning) {
                            stop();
                        }
                        System.out.println("Выход из системы...");
                        break;

                    default:
                        System.out.println(" Неверный выбор! Пожалуйста, выберите от 0 до 8.");
                }

            } catch (InputMismatchException e) {
                System.out.println("Ошибка: Пожалуйста, введите число!");
                scanner.next(); // Очистка неверного ввода
            } catch (InterruptedException e) {
                System.out.println("Операция прервана!");
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                System.out.println("Произошла ошибка: " + e.getMessage());
            }
        }

        scanner.close();
        System.out.println("Программа завершена. До свидания!");
    }

    private void runPerformanceTest() throws InterruptedException {
        System.out.println("\n ТЕСТ ПРОИЗВОДИТЕЛЬНОСТИ ");
        System.out.println("Запуск теста на 30 секунд...");

        long startTime = System.currentTimeMillis();
        start();
        Thread.sleep(30000);
        stop();

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        System.out.println("\nРезультаты теста:");
        System.out.println("Время работы: " + duration + " мс");
        System.out.println("Обработано заказов: " + totalOrdersServed);
        System.out.println("Средняя скорость: " +
                String.format("%.2f", (totalOrdersServed * 1000.0 / duration)) + " заказов/сек");


        totalOrdersServed = 0;
    }

    public static void main(String[] args) {
        RestaurantManagementSystem restaurant = new RestaurantManagementSystem();
        restaurant.showMainMenu();
    }
}