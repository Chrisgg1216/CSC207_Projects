package entity;

/** A named category for new income or spending entries. Names are unique across types. */
public final class Category {

    private final String name;
    private final TransactionType type;

    public Category(String name) {
        this(name, TransactionType.SPENDING);
    }

    public Category(String name, TransactionType type) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name is required.");
        }
        this.name = name.trim();
        if (type == null) {
            throw new IllegalArgumentException("Category type is required.");
        }
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public TransactionType getType() {
        return type;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Category && name.equalsIgnoreCase(((Category) o).name);
    }

    @Override
    public int hashCode() {
        int hash = 0;
        for (int codePoint : name.codePoints().toArray()) {
            hash = 31 * hash + Character.toLowerCase(Character.toUpperCase(codePoint));
        }
        return hash;
    }

    @Override
    public String toString() {
        return name;
    }
}
