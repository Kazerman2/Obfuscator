import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class Inventory {

    private final List<Item> items = new ArrayList<>();
    private int totalCount;

    public void addItem(String title, int quantity, double price) {
        items.add(new Item(title, quantity, price));
        totalCount += quantity;
    }

    public double totalCost() {
        double sum = 0;
        for (Item item : items) {
            sum += item.cost();
        }
        return sum;
    }

    public Item mostExpensive() {
        return items.stream().max(Comparator.comparingDouble(Item::cost)).orElse(null);
    }

    public int getTotalCount() {
        return totalCount;
    }

    public static void main(String[] args) {
        Inventory inventory = new Inventory();
        inventory.addItem("Keyboard", 3, 25.5);
        inventory.addItem("Monitor", 2, 140.0);
        inventory.addItem("Mouse", 5, 12.0);
        System.out.println("Items: " + inventory.getTotalCount());
        System.out.println("Total cost: " + inventory.totalCost());
        System.out.println("Most expensive: " + inventory.mostExpensive());
    }

    static class Item {

        private final String title;
        private final int quantity;
        private final double price;

        Item(String title, int quantity, double price) {
            this.title = title;
            this.quantity = quantity;
            this.price = price;
        }

        double cost() {
            return quantity * price;
        }

        @Override
        public String toString() {
            return title + " x" + quantity;
        }
    }
}
