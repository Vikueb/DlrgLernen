package de.vikueb.dlrglernen.screenshots

import androidx.compose.ui.graphics.toArgb
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziATFAccessibilityCheckOptions
import com.github.takahirom.roborazzi.RoborazziATFAccessibilityChecker
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityViewCheckResult
import com.google.android.apps.common.testing.accessibility.framework.checks.TextContrastCheck
import com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement
import de.vikueb.dlrglernen.ui.theme.DarkColors
import de.vikueb.dlrglernen.ui.theme.LightColors
import org.hamcrest.Description
import org.hamcrest.Matchers.anyOf
import org.hamcrest.TypeSafeMatcher

/**
 * Google's Accessibility Test Framework (ATF) through Roborazzi, on Robolectric (F.15): labels, touch targets,
 * contrast, duplicate speakable text and the rest of the latest preset. Warnings fail too: contrast is a warning in
 * ATF. Design note and findings: docs/design/accessibility-checks.md.
 */
@OptIn(ExperimentalRoborazziApi::class)
val AccessibilityChecks =
    RoborazziATFAccessibilityCheckOptions(
        RoborazziATFAccessibilityChecker(
            preset = AccessibilityCheckPreset.LATEST,
            suppressions = anyOf(OutlinedFieldBorder, InactiveControl),
        ),
        failureLevel = RoborazziATFAccessibilityChecker.CheckLevel.Warning,
    )

/**
 * False positive: ATF estimates an outlined text field's text colour as its most frequent non-background colour,
 * which is the border (`outline`, 3.87–4.37:1). The text itself is `onSurface` (over 13:1, see the screenshots).
 * Only a contrast result of a text field whose estimated foreground is exactly the outline colour is suppressed.
 */
private object OutlinedFieldBorder : TypeSafeMatcher<AccessibilityViewCheckResult>() {
    private val outlines = setOf(LightColors.outline.toArgb(), DarkColors.outline.toArgb())

    override fun matchesSafely(result: AccessibilityViewCheckResult) =
        result.accessibilityHierarchyCheck == TextContrastCheck::class.java &&
            result.element?.className?.toString() == "android.widget.EditText" &&
            result.metadata?.getInt(TextContrastCheck.KEY_FOREGROUND_COLOR) in outlines

    override fun describeTo(description: Description) {
        description.appendText("the contrast of an outlined text field's border")
    }
}

/**
 * Not a finding: WCAG 1.4.3 exempts text of an inactive control from the contrast minimum, and Material shows a
 * disabled control at 38 % opacity on purpose (e.g. „Ganze Unterlage“ with the on-device model). Only the contrast
 * result of an element inside a disabled control (the label is a child of the disabled segment) is suppressed; the
 * control's state is announced ("deaktiviert").
 */
private object InactiveControl : TypeSafeMatcher<AccessibilityViewCheckResult>() {
    override fun matchesSafely(result: AccessibilityViewCheckResult) =
        result.accessibilityHierarchyCheck == TextContrastCheck::class.java &&
            generateSequence<ViewHierarchyElement>(result.element) { it.parentView }.any { !it.isEnabled }

    override fun describeTo(description: Description) {
        description.appendText("the contrast of a disabled control")
    }
}
