package lk.lendivo.catalogue.exception;

public class RentalItemImageNotFoundException extends RuntimeException {

    public RentalItemImageNotFoundException() {
        super("Rental item image was not found.");
    }
}
