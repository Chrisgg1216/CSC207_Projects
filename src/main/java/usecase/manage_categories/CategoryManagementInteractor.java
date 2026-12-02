package usecase.manage_categories;

import entity.TransactionType;
import usecase.port.CategoryManagementDataAccess;
import usecase.port.LedgerAccessException;

public final class CategoryManagementInteractor implements CategoryManagementInputBoundary {
    private final CategoryManagementDataAccess categories;
    private final CategoryManagementOutputBoundary presenter;

    public CategoryManagementInteractor(CategoryManagementDataAccess categories,
                                        CategoryManagementOutputBoundary presenter) {
        this.categories = categories;
        this.presenter = presenter;
    }

    @Override
    public void list() {
        presenter.present(categories.findAllCategories(), "", false);
    }

    @Override
    public void add(String name, TransactionType type) {
        change(() -> categories.addCategory(name, type), "Category added.");
    }

    @Override
    public void rename(String currentName, String newName) {
        change(() -> categories.renameCategory(currentName, newName), "Category renamed.");
    }

    @Override
    public void delete(String name) {
        change(() -> categories.deleteCategory(name), "Category deleted.");
    }

    private void change(Runnable operation, String success) {
        try {
            operation.run();
        } catch (IllegalArgumentException | LedgerAccessException ex) {
            presenter.present(categories.findAllCategories(), ex.getMessage(), true);
            return;
        }
        presenter.present(categories.findAllCategories(), success, false);
    }
}
