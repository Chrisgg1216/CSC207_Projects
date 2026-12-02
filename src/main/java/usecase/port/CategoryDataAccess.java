package usecase.port;

import entity.Category;
import entity.TransactionType;

import java.util.List;

/** Category lookup for transactions and budgets. */
public interface CategoryDataAccess {
    List<Category> findAllCategories();

    default boolean exists(String name) {
        return findAllCategories().stream()
                .anyMatch(category -> category.getName().equalsIgnoreCase(name));
    }

    default boolean exists(String name, TransactionType type) {
        return findAllCategories().stream()
                .anyMatch(category -> category.getType() == type && category.getName().equalsIgnoreCase(name));
    }

    default List<String> findAllNames(TransactionType type) {
        return findAllCategories().stream().filter(category -> category.getType() == type)
                .map(Category::getName).toList();
    }
}
