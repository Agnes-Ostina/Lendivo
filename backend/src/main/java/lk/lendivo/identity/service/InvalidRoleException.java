package lk.lendivo.identity.service;

public class InvalidRoleException extends RuntimeException {

    public InvalidRoleException() {
        super("The specified account role is not valid.");
    }
}
