package lk.lendivo.identity.service;

public class ForbiddenRoleRegistrationException extends RuntimeException {

    public ForbiddenRoleRegistrationException() {
        super("Self-registration with the requested role is not permitted.");
    }
}
