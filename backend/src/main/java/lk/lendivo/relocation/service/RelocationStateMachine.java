package lk.lendivo.relocation.service;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import lk.lendivo.relocation.domain.RelocationSubmissionStatus;
import lk.lendivo.relocation.exception.RelocationConflictException;
import org.springframework.stereotype.Component;

/**
 * Pure, backend-enforced state machine governing every legal status transition
 * in the relocation sell-to-shop lifecycle.
 */
@Component
public class RelocationStateMachine {

    private static final Map<RelocationSubmissionStatus, Set<RelocationSubmissionStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(RelocationSubmissionStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.SUBMITTED,
                EnumSet.of(
                        RelocationSubmissionStatus.UNDER_REVIEW,
                        RelocationSubmissionStatus.REJECTED,
                        RelocationSubmissionStatus.WITHDRAWN
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.UNDER_REVIEW,
                EnumSet.of(
                        RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED,
                        RelocationSubmissionStatus.OFFER_MADE,
                        RelocationSubmissionStatus.SHOP_ACCEPTED,
                        RelocationSubmissionStatus.REJECTED,
                        RelocationSubmissionStatus.WITHDRAWN
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED,
                EnumSet.of(
                        RelocationSubmissionStatus.INFORMATION_PROVIDED,
                        RelocationSubmissionStatus.REJECTED,
                        RelocationSubmissionStatus.WITHDRAWN
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.INFORMATION_PROVIDED,
                EnumSet.of(
                        RelocationSubmissionStatus.UNDER_REVIEW,
                        RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED,
                        RelocationSubmissionStatus.OFFER_MADE,
                        RelocationSubmissionStatus.SHOP_ACCEPTED,
                        RelocationSubmissionStatus.REJECTED,
                        RelocationSubmissionStatus.WITHDRAWN
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.OFFER_MADE,
                EnumSet.of(
                        RelocationSubmissionStatus.OFFER_ACCEPTED,
                        RelocationSubmissionStatus.OFFER_DECLINED,
                        RelocationSubmissionStatus.REJECTED,
                        RelocationSubmissionStatus.WITHDRAWN
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.OFFER_ACCEPTED,
                EnumSet.of(
                        RelocationSubmissionStatus.SHOP_ACCEPTED,
                        RelocationSubmissionStatus.REJECTED
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.OFFER_DECLINED,
                EnumSet.of(
                        RelocationSubmissionStatus.UNDER_REVIEW,
                        RelocationSubmissionStatus.OFFER_MADE,
                        RelocationSubmissionStatus.REJECTED,
                        RelocationSubmissionStatus.WITHDRAWN
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.SHOP_ACCEPTED,
                EnumSet.of(
                        RelocationSubmissionStatus.COMPLETED
                )
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.REJECTED,
                EnumSet.noneOf(RelocationSubmissionStatus.class)
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.WITHDRAWN,
                EnumSet.noneOf(RelocationSubmissionStatus.class)
        );
        ALLOWED_TRANSITIONS.put(
                RelocationSubmissionStatus.COMPLETED,
                EnumSet.noneOf(RelocationSubmissionStatus.class)
        );
    }

    public boolean canTransition(RelocationSubmissionStatus from, RelocationSubmissionStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public void assertCanTransition(RelocationSubmissionStatus from, RelocationSubmissionStatus to) {
        if (!canTransition(from, to)) {
            throw new RelocationConflictException(
                    "Invalid relocation submission transition from " + from + " to " + to + ".");
        }
    }
}
