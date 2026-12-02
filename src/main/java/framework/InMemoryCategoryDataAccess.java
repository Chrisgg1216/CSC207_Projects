package framework;

import entity.Category;
import usecase.port.CategoryDataAccess;

import java.util.List;

/** In-memory category lookup used by tests. */
public class InMemoryCategoryDataAccess implements CategoryDataAccess {
    @Override
    public List<Category> findAllCategories() {
        return LedgerJson.emptyLedger().categories();
    }
}
