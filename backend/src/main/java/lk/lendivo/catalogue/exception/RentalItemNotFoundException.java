package lk.lendivo.catalogue.exception;

public class RentalItemNotFoundException extends RuntimeException {

    public RentalItemNotFoundException() {
        super("Rental item was not found.");
    }
}
