package lk.lendivo.catalogue.exception;

public class ItemCategoryNotFoundException extends RuntimeException {

    public ItemCategoryNotFoundException() {
        super("Selected item category was not found or is inactive.");
    }
}
