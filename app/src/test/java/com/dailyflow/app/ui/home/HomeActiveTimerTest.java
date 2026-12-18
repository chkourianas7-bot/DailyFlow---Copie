package com.dailyflow.app.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Chronometer;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.core.app.ApplicationProvider;

import com.dailyflow.app.R;
import com.dailyflow.app.TestDailyFlowApp;
import com.dailyflow.app.data.model.ActiveTimer;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Guards the binding of the running-session snapshot shown on Home. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = TestDailyFlowApp.class)
public class HomeActiveTimerTest {

    private Context themed;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        themed = new ContextThemeWrapper(context, R.style.Theme_DailyFlow);
    }

    @Test
    public void activeSessionBindsNextActionAndChronometer() {
        View card = inflateCard();
        HomeFragment.ActiveTimerHolder holder = new HomeFragment.ActiveTimerHolder(card);

        // A wildly old wall-clock start must not matter: the snapshot carries monotonic
        // elapsed time from HomeViewModel.
        ActiveTimer timer = new ActiveTimer(1L, 1L, "Draft", "Write intro",
                1_000L, 5_000L, "2026-05-20");
        holder.bind(timer);

        assertEquals(View.VISIBLE, card.getVisibility());
        assertEquals("Draft", text(card, R.id.active_task_title));
        assertEquals("Write intro", text(card, R.id.active_task_next_action));

        Chronometer chronometer = card.findViewById(R.id.active_task_chronometer);
        long expectedBase = SystemClock.elapsedRealtime() - 5_000L;
        assertEquals(expectedBase, chronometer.getBase(), 500L);
        assertTrue("Chronometer must count from the monotonic elapsed snapshot",
                SystemClock.elapsedRealtime() - chronometer.getBase() >= 4_000L);
    }

    @Test
    public void emptyNextActionIsHidden() {
        View card = inflateCard();
        HomeFragment.ActiveTimerHolder holder = new HomeFragment.ActiveTimerHolder(card);

        holder.bind(new ActiveTimer(1L, 1L, "Draft", "",
                1_000L, 0L, "2026-05-20"));

        assertEquals(View.GONE,
                card.findViewById(R.id.active_task_next_action).getVisibility());
    }

    @Test
    public void missingSessionHidesTheCard() {
        View card = inflateCard();
        HomeFragment.ActiveTimerHolder holder = new HomeFragment.ActiveTimerHolder(card);

        holder.bind(null);

        assertEquals(View.GONE, card.getVisibility());
    }

    private View inflateCard() {
        return LayoutInflater.from(themed).inflate(R.layout.card_active_task, null, false);
    }

    private static String text(View root, int id) {
        return ((TextView) root.findViewById(id)).getText().toString();
    }
}
