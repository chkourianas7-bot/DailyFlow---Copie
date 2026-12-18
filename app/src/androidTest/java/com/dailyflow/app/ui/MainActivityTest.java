package com.dailyflow.app.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isSelected;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.dailyflow.app.R;
import com.dailyflow.app.ui.main.MainActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class MainActivityTest {

    @Test
    public void bottomNavigationAndFabAreVisibleOnLaunch() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.bottom_nav)).check(matches(isDisplayed()));
            onView(withId(R.id.fab_add)).check(matches(isDisplayed()));
            onView(withId(R.id.nav_home)).check(matches(isSelected()));
        }
    }

    @Test
    public void tabsSwitchBetweenMainScreens() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.nav_tasks)).perform(click());
            onView(withText(R.string.my_tasks)).check(matches(isDisplayed()));

            onView(withId(R.id.nav_progress)).perform(click());
            onView(withText(R.string.monthly_progress)).check(matches(isDisplayed()));

            onView(withId(R.id.nav_profile)).perform(click());
            onView(withId(R.id.profile_name)).check(matches(isDisplayed()));
        }
    }
}
