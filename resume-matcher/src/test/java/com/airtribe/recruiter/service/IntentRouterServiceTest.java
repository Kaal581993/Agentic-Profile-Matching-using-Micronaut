package com.airtribe.recruiter.service;

import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class IntentRouterServiceTest {

    private IntentRouterService router;

    @BeforeEach
    void setUp() {
        router = new IntentRouterService();
    }

    @ParameterizedTest
    @CsvSource({
            "'Find me candidates with React and 3+ years experience', NEW_JD_SEARCH",
            "'Compare the top 3 matches side by side', COMPARE_CANDIDATES",
            "'Head to head comparison of Alice and Bob', COMPARE_CANDIDATES",
            "'Why did John rank higher than Jane?', EXPLAIN_RANKING",
            "'Explain ranking changes after refinement', EXPLAIN_RANKING",
            "'Actually, also require TypeScript and bump minimum experience to 5 years', REFINE_REQUIREMENTS",
            "'Update must-have skills to include Docker', REFINE_REQUIREMENTS",
            "'Generate interview questions for the borderline candidate', GENERATE_QUESTIONS",
            "'Give me screening questions for Alice', GENERATE_QUESTIONS",
            "'end session', END_SESSION",
            "'exit', END_SESSION",
            "'quit now', END_SESSION"
    })
    void classify_happyKnownIntents_returnsExpectedIntent(String message, UserIntent expected) {
        // Arrange -> parameterized

        // Act
        UserIntent actual = router.classify(message);

        // Assert
        assertThat(actual).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "hello there", "tell me a story"})
    void classify_unhappyBlankOrUnrecognized_defaultsToNewJdSearch(String input) {
        // Arrange -> parameterized

        // Act
        UserIntent actual = router.classify(input);

        // Assert
        assertThat(actual).isEqualTo(UserIntent.NEW_JD_SEARCH);
    }
}
