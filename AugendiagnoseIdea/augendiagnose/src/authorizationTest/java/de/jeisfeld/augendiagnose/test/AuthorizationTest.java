package de.jeisfeld.augendiagnose.test;

import android.app.Activity;
import android.content.Intent;

import androidx.test.core.app.ActivityScenario;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import de.jeisfeld.augendiagnoselib.Application;
import de.jeisfeld.augendiagnoselib.Application.AuthorizationLevel;
import de.jeisfeld.augendiagnoselib.R;
import de.jeisfeld.augendiagnoselib.util.GoogleBillingHelper;
import de.jeisfeld.augendiagnoselib.util.PreferenceUtil;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class AuthorizationTest extends DeviceTest {
    private static final String UNLOCKER_PACKAGE = "de.jeisfeld.augendiagnoseunlocker";
    private static final String PLAY_PACKAGE = "com.android.vending";

    @Test
    public void installedUnlockerGrantsFullAccess() throws Exception {
        assumeTrue("Enable with -e unlocker true after installing the companion APK",
                "true".equals(argument("unlocker")));
        requirePhotoFolderGrant();
        assertNotNull("Install Iridology Unlocker", context.getPackageManager().getLaunchIntentForPackage(UNLOCKER_PACKAGE));

        clearEntitlements();
        setBoolean(R.string.key_tip_firstuse, true);
        PreferenceUtil.setSharedPreferenceIntString(R.string.key_internal_stored_version, Application.getVersion());
        PreferenceUtil.setSharedPreferenceLong(R.string.key_statistics_firststarttime, System.currentTimeMillis());
        assertEquals(AuthorizationLevel.TRIAL_ACCESS, Application.getAuthorizationLevel());

        Intent main = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        assertNotNull(main);
        try (ActivityScenario<Activity> ignored = ActivityScenario.launch(main)) {
            await("authorization from the installed Unlocker",
                    () -> PreferenceUtil.getSharedPreferenceBoolean(R.string.key_internal_has_unlocker_app));
            assertEquals(AuthorizationLevel.FULL_ACCESS, Application.getAuthorizationLevel());
            assertEquals(0, PreferenceUtil.getSharedPreferenceInt(R.string.key_internal_unlocker_app_retries, -1));
        }
    }

    @Test
    public void unavailablePlayUsesCachedPackAndSubscriptionIndependently() throws Exception {
        assumeTrue("Run on a system image without Play Store",
                context.getPackageManager().getLaunchIntentForPackage(PLAY_PACKAGE) == null);
        clearEntitlements();
        assertFalse(queryPremium());

        setBoolean(R.string.key_internal_has_premium_pack, true);
        assertTrue(queryPremium());
        assertEquals(AuthorizationLevel.FULL_ACCESS, Application.getAuthorizationLevel());

        setBoolean(R.string.key_internal_has_premium_pack, false);
        setBoolean(R.string.key_internal_has_premium_subscription, true);
        assertTrue(queryPremium());
        assertEquals(AuthorizationLevel.FULL_ACCESS, Application.getAuthorizationLevel());
    }

    @Test
    public void playInventoryAndStartupEntitlementAgree() throws Exception {
        String owned = argument("playOwned");
        assumeTrue("Supply -e playOwned none|pack|subscription on a licensed Play test account", owned != null);
        assertTrue("playOwned must be none, pack, or subscription",
                "none".equals(owned) || "pack".equals(owned) || "subscription".equals(owned));
        assertNotNull("Google Play Store is required", context.getPackageManager().getLaunchIntentForPackage(PLAY_PACKAGE));
        clearEntitlements();

        AtomicBoolean pack = new AtomicBoolean();
        AtomicBoolean subscription = new AtomicBoolean();
        CountDownLatch inventory = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> GoogleBillingHelper.getInstance(context).queryProductDetails((packs, subscriptions) -> {
            if (packs == null || subscriptions == null || packs.isEmpty() || subscriptions.isEmpty()) {
                return;
            }
            pack.set(packs.stream().anyMatch(GoogleBillingHelper.ProductPurchase::isPurchased));
            subscription.set(subscriptions.stream().anyMatch(GoogleBillingHelper.ProductPurchase::isPurchased));
            inventory.countDown();
        }));
        assertTrue("Play did not return both catalogs for this test account", inventory.await(30, TimeUnit.SECONDS));
        assertEquals("Owned pack in inventory", "pack".equals(owned), pack.get());
        assertEquals("Owned subscription in inventory", "subscription".equals(owned), subscription.get());
        assertEquals("Startup purchase query", !"none".equals(owned), queryPremium());
        assertEquals("Pack entitlement", pack.get(), PreferenceUtil.getSharedPreferenceBoolean(R.string.key_internal_has_premium_pack));
        assertEquals("Subscription entitlement", subscription.get(),
                PreferenceUtil.getSharedPreferenceBoolean(R.string.key_internal_has_premium_subscription));
        assertEquals(!"none".equals(owned), Application.getAuthorizationLevel() == AuthorizationLevel.FULL_ACCESS);
    }

    private boolean queryPremium() throws InterruptedException {
        AtomicBoolean premium = new AtomicBoolean();
        CountDownLatch result = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> GoogleBillingHelper.getInstance(context).hasPremiumPack(isPremium -> {
            premium.set(isPremium);
            result.countDown();
        }));
        assertTrue("Play Billing did not report an entitlement result", result.await(30, TimeUnit.SECONDS));
        return premium.get();
    }

    private void clearEntitlements() {
        PreferenceUtil.removeSharedPreference(R.string.key_user_key);
        setBoolean(R.string.key_internal_has_unlocker_app, false);
        setBoolean(R.string.key_internal_has_premium_pack, false);
        setBoolean(R.string.key_internal_has_premium_subscription, false);
    }

    private static void setBoolean(int resource, boolean value) {
        PreferenceUtil.setSharedPreferenceBoolean(resource, value);
    }
}
