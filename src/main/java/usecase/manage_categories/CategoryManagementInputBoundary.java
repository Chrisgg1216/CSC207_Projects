package usecase.manage_categories;

import entity.TransactionType;

public interface CategoryManagementInputBoundary {
    void list();

    void add(String name, TransactionType type);

    void rename(String currentName, String newName);

    void delete(String name);
}
