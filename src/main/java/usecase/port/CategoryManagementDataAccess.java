package usecase.port;

import entity.TransactionType;

/** Category edits preserve references held by transactions and budgets. */
public interface CategoryManagementDataAccess extends CategoryDataAccess {
    void addCategory(String name, TransactionType type);

    void renameCategory(String currentName, String newName);

    void deleteCategory(String name);
}
