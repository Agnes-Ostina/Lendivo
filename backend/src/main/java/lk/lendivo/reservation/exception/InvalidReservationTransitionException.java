package lk.lendivo.reservation.exception;

public class InvalidReservationTransitionException extends RuntimeException {

    public InvalidReservationTransitionException(String message) {
        super(message);
    }
}
