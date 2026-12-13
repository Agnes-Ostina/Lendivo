package lk.lendivo.relocation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import lk.lendivo.relocation.domain.RelocationSubmissionStatus;
import lk.lendivo.relocation.exception.RelocationConflictException;
import org.junit.jupiter.api.Test;

class RelocationStateMachineTests {

    private final RelocationStateMachine stateMachine = new RelocationStateMachine();

    @Test
    void permitsExpectedLifecycleTransitions() {
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.SUBMITTED, RelocationSubmissionStatus.UNDER_REVIEW)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.UNDER_REVIEW, RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED, RelocationSubmissionStatus.INFORMATION_PROVIDED)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.INFORMATION_PROVIDED, RelocationSubmissionStatus.OFFER_MADE)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.OFFER_MADE, RelocationSubmissionStatus.OFFER_ACCEPTED)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.OFFER_MADE, RelocationSubmissionStatus.OFFER_DECLINED)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.OFFER_ACCEPTED, RelocationSubmissionStatus.SHOP_ACCEPTED)).isTrue();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.SHOP_ACCEPTED, RelocationSubmissionStatus.COMPLETED)).isTrue();
    }

    @Test
    void rejectsInvalidShortcutsAndTerminalStateMutations() {
        // Seller accepting an offer cannot jump straight to COMPLETED without explicit SHOP_ACCEPTED
        assertThatThrownBy(() -> stateMachine.assertCanTransition(
                RelocationSubmissionStatus.OFFER_ACCEPTED, RelocationSubmissionStatus.COMPLETED))
                .isInstanceOf(RelocationConflictException.class);

        // Withdrawal is forbidden after OFFER_ACCEPTED or SHOP_ACCEPTED
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.OFFER_ACCEPTED, RelocationSubmissionStatus.WITHDRAWN)).isFalse();
        assertThat(stateMachine.canTransition(
                RelocationSubmissionStatus.SHOP_ACCEPTED, RelocationSubmissionStatus.WITHDRAWN)).isFalse();

        // Rejected, withdrawn, and completed are strictly terminal
        for (RelocationSubmissionStatus terminal : new RelocationSubmissionStatus[]{
                RelocationSubmissionStatus.REJECTED,
                RelocationSubmissionStatus.WITHDRAWN,
                RelocationSubmissionStatus.COMPLETED
        }) {
            for (RelocationSubmissionStatus target : RelocationSubmissionStatus.values()) {
                assertThat(stateMachine.canTransition(terminal, target)).isFalse();
            }
        }
    }
}
