package kr.ac.chosun.mspace.assistant.agent.chat.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 가림 규칙 회귀: 시각 문자열은 그대로, 입실 번호·학번·전화번호는 계속 가린다 */
class PrivacyMaskTest {

    @Test
    @DisplayName("ISO 시각의 마이크로초 6자리(.123456)는 입실 번호로 보지 않는다")
    void keepsMicrosecondsInTimestamps() {
        // Linux·macOS JDK의 Clock.instant()는 마이크로초까지 나와서 확인 카드 만료 시각이 이 모양이 된다
        String expiresAt = "2026-12-07T23:15:42.482913+09:00";

        assertThat(PrivacyMask.mask(expiresAt)).isEqualTo(expiresAt);
        assertThat(PrivacyMask.mask("만료 2026-12-07T14:15:42.123456Z 전에 눌러 주세요"))
                .isEqualTo("만료 2026-12-07T14:15:42.123456Z 전에 눌러 주세요");
    }

    @Test
    @DisplayName("밀리초·초 단위 시각도 그대로 둔다")
    void keepsOtherTimestamps() {
        assertThat(PrivacyMask.mask("2026-12-07T23:15:42.482+09:00")).isEqualTo("2026-12-07T23:15:42.482+09:00");
        assertThat(PrivacyMask.mask("2026-12-07T23:15:42+09:00")).isEqualTo("2026-12-07T23:15:42+09:00");
        assertThat(PrivacyMask.mask("14:00–16:00")).isEqualTo("14:00–16:00");
    }

    @Test
    @DisplayName("입실 번호 6자리는 문장 어디에 있든 계속 가린다")
    void stillMasksAccessCodes() {
        assertThat(PrivacyMask.mask("482913 맞아?")).isEqualTo("[입실 번호] 맞아?");
        assertThat(PrivacyMask.mask("번호가 482913이야")).isEqualTo("번호가 [입실 번호]이야");
        assertThat(PrivacyMask.mask("번호는 482913.")).isEqualTo("번호는 [입실 번호].");
        assertThat(PrivacyMask.mask("1.482913")).isEqualTo("1.[입실 번호]");
        assertThat(PrivacyMask.mask("14:30 482913")).isEqualTo("14:30 [입실 번호]");
    }

    @Test
    @DisplayName("학번·전화번호 가림은 그대로다")
    void stillMasksOtherPersonalData() {
        assertThat(PrivacyMask.mask("학번 20230001, 010-1234-5678"))
                .isEqualTo("학번 [학번], [전화번호]");
    }
}
