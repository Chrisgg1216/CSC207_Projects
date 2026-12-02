package usecase.manage_categories;

import entity.Category;

import java.util.List;

public interface CategoryManagementOutputBoundary {
    void present(List<Category> categories, String message, boolean error);
}
