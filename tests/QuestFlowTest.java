package org.questtools.rootcleanup;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.os.Looper;
import android.provider.Settings;
import android.app.AlertDialog;
import java.util.*;
import java.lang.reflect.*;

// Standalone Robolectric 4.14.1 / JUnit 4 tests. No actual su command or reboot.
// Exercise Android views on a narrow panel, using fake results for the root guide.
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, qualifiers = "w360dp-h600dp-mdpi")
public class QuestFlowTest {
    MainActivity app;
    ActivityController<MainActivity> controller;
    SharedPreferences prefs;
    View root;
    @Before public void start() {
        org.robolectric.shadows.ShadowProcess.setUid(10102);
        prefs = RuntimeEnvironment.getApplication().getSharedPreferences("beta",0);
        prefs.edit().clear().commit();
        launch();
    }
    private void launch() {
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        app = controller.get();
        root = app.getWindow().getDecorView();
        idle();
    }
    private void idle() { shadowOf(Looper.getMainLooper()).idle(); }
    private TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView)v).getText().toString().startsWith(text))
            return (TextView)v;
        if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                TextView t=find(g.getChildAt(i),text);
                if(t!=null)return t;
            }
        }
        return null;
    }
    private TextView get(String s) {
        TextView v=find(root,s);
        assertNotNull("Missing view: "+s,v);
        return v;
    }
    private void tap(String s) {
        TextView v=get(s);
        assertTrue(v.isEnabled());
        if(v instanceof CheckBox) {
            boolean old=((CheckBox)v).isChecked();
            v.performClick();
            assertNotEquals(old,((CheckBox)v).isChecked());
        } else {
            View clickable = v;
            while (!clickable.isClickable() && clickable.getParent() instanceof View)
                clickable = (View)clickable.getParent();
            assertTrue("No action for "+s, clickable.performClick());
        }
        idle();
    }
    private void agree() {
        get("Beta Terms of Service");
        assertFalse(get("Agree and continue").isEnabled());
        tap("I have read");
        tap("Agree and continue");
        get("Scan headset");
        assertEquals(FlowKt.TERMS_REVISION, prefs.getInt("terms",0));
    }
    private void confirm(boolean yes) {
        AlertDialog d=getLatestAlertDialog();
        assertNotNull(d);
        assertTrue(d.isShowing());
        assertTrue(d.getButton(yes ? -1 : -2).performClick());
        idle();
    }
    private void waitFor(String s) throws Exception {
        for(int i=0;i<150 && find(root,s)==null;i++) { Thread.sleep(20); idle(); }
        get(s);
    }
    @Test public void decline() {
        get("Beta Terms of Service");
        assertNull(find(root,"Scan headset"));
        assertNull(find(root,"Scan options"));
        tap("Decline and exit");
        assertTrue(app.isFinishing());
        assertTrue(prefs.getAll().isEmpty());
    }
    @Test public void termsAndCancellation() {
        agree();
        tap("Scan options"); tap("Use existing root"); tap("Review root request");
        confirm(false);
        get("Use existing root");
        assertNull(find(root,"Start guided cleanup"));
        controller.pause().stop().destroy();
        launch();
        get("Scan headset");
        tap("Help & beta terms"); tap("Review beta terms");
        tap("Withdraw agreement");
        confirm(true);
        assertTrue(prefs.getAll().isEmpty());
        assertTrue(app.isFinishing());
    }
    @Test public void limitedScanAndCompare() throws Exception {
        agree();
        Settings.Global.putInt(app.getContentResolver(),Settings.Global.BOOT_COUNT,23);
        tap("Scan headset");
        waitFor("Scan results");
        assertNull(find(root,"Start guided cleanup"));
        tap("Details & log"); tap("View all checks");
        get("Root apps");
        get("Tiramisu");
        tap("Back to results");
        tap("Details & log"); tap("Save for comparison");
        confirm(true);
        waitFor("Before and after");
        get("Same boot");
        assertTrue(prefs.contains("before"));
        controller.pause().stop().destroy();
        Settings.Global.putInt(RuntimeEnvironment.getApplication().getContentResolver(),Settings.Global.BOOT_COUNT,24);
        launch();
        get("Restart detected");
        tap("Scan and compare");
        waitFor("Scan results");
        tap("Compare scans");
        get("Restart detected");
        tap("Clear saved scan");
        confirm(true);
        assertFalse(prefs.contains("before"));
    }
    @Test public void guideAndConfirmationGuards() throws Exception {
        agree();
        List<Finding> apps = new ArrayList<>();
        for (String id : ResultKt.getApps().keySet())
            apps.add(ResultKt.packageFinding(id, id.equals("tir.am.isu")?Result.YES:Result.NO));
        ScanReport r = new ScanReport(ResultKt.rootResponse(0,"0"),apps,
            Collections.<Finding>emptyList(),true,Collections.<String,Finding>emptyMap());
        Field f = MainActivity.class.getDeclaredField("report");
        f.setAccessible(true);
        f.set(app,r);
        Method m = MainActivity.class.getDeclaredMethod("render", ScanReport.class);
        m.setAccessible(true);
        m.invoke(app,r);
        idle();
        tap("Start guided cleanup");
        get("Open Tiramisu");
        assertNull(find(root,"Request restart"));
        assertFalse(get("Next – review apps").isEnabled());
        tap("Open Tiramisu");
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        tap("I reviewed these");
        tap("Next – review apps");
        get("STEP 2 OF 3");
        String remove = find(root,"Uninstall Tiramisu")!=null ? "Uninstall Tiramisu" : "Settings for Tiramisu";
        tap(remove);
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        tap("Next – restart instructions");
        get("STEP 3 OF 3");
        tap("Request restart");
        confirm(false);
        assertNull(find(root,"Restart requested"));
        tap("Previous step");
        get("STEP 2 OF 3");
        tap("End guide");
        get("Scan results");
        assertNull(find(root,"Request restart"));
    }

    @Test public void previousTermsInvalidated() {
        controller.pause().stop().destroy();
        prefs.edit().putInt("terms",FlowKt.TERMS_REVISION+1).commit();
        launch();
        get("Beta Terms of Service");
        assertNull(find(root,"Scan options"));
        assertFalse(get("Agree and continue").isEnabled());
    }
    @Test public void denialBlocksGuide() throws Exception {
        agree();
        ScanReport r = new ScanReport(ResultKt.rootUnknown("Permission denied"),Collections.<Finding>emptyList(),
            Collections.<Finding>emptyList(),true,Collections.<String,Finding>emptyMap());
        Method render=MainActivity.class.getDeclaredMethod("render",ScanReport.class);
        render.setAccessible(true);
        render.invoke(app,r);
        idle();
        assertNull(find(root,"Start guided cleanup"));
        assertNull(find(root,"Request restart"));
        get("Permission denied");
        get("Some checks are unknown"); tap("Details & log");
        tap("Permissions & log");
        AlertDialog d=getLatestAlertDialog();
        assertTrue(d.isShowing());
        assertNotNull(find(d.getWindow().getDecorView(),"Root access • Could not check"));
    }
    @Test public void deepConsentAndOffByDefault() throws Exception {
        agree();
        tap("Scan options");
        assertFalse(((CheckBox)get("Use existing root")).isChecked());
        assertFalse(((CheckBox)get("Check shared files")).isChecked());
        tap("Use existing root");
        tap("Review root request");
        confirm(false);
        get("Review root request");
        assertNull(find(root,"Scan results"));
        tap("Use existing root");
        tap("Scan headset");
        confirm(true);
        waitFor("Scan results");
        Field report = MainActivity.class.getDeclaredField("report");
        report.setAccessible(true);
        ScanReport current = (ScanReport)report.get(app);
        assertFalse(current.getRequested());
        assertFalse(current.getDeep().getUsedRoot());
        assertNull(current.getDeep().getShared());
        assertEquals(Result.UNKNOWN,current.getRoot().getResult());
        get("Root test was off"); tap("Details & log");
        tap("Browse all apps");
        tap("Search all apps");
        tap("Back to results");
        tap("System files");
        get("Folder coverage");
        get("/data/adb");
        get("Could not check");
        tap("Back to results");
        assertNull(find(root,"Start guided cleanup"));
    }

    private void simulatedDeep(InstalledApp item) throws Exception {
        Download file = new Download("Download/test.apk","tir.am.isu","testDigest",12L,42L);
        DeepReport deep = new DeepReport(new AppList(Collections.singletonList(item),false),
            Collections.singletonList(new Folder("/system",Collections.singletonList("/system/bin/su"),false)),
            new Shared(Collections.singletonList(file),3,false),false);
        ScanReport r = new ScanReport(ResultKt.rootUnknown("No grant"),Collections.<Finding>emptyList(),
            Collections.<Finding>emptyList(),false,Collections.<String,Finding>emptyMap(),deep);
        Field f=MainActivity.class.getDeclaredField("report");
        f.setAccessible(true);
        f.set(app,r);
        Method render=MainActivity.class.getDeclaredMethod("render",ScanReport.class);
        render.setAccessible(true);
        render.invoke(app,r);
        idle();
    }
    @Test public void protectSystemAndCancelInstaller() throws Exception {
        agree();
        simulatedDeep(new InstalledApp("example.system","Magisk example",true,false,false,1002,1L));
        tap("Known apps");
        get("Read-only");
        assertNull(find(root,"Uninstall app"));
        assertNull(find(root,"Review in settings"));
        assertNull(find(root,"Review removal"));
        tap("Back to results");
        tap("Shared files");
        get("Download/test.apk");
        tap("Delete installer");
        confirm(false);
        get("Download/test.apk");
        tap("Delete installer");
        confirm(true);
        waitFor("Shared files");
        get("Download/test.apk");
        assertTrue(getLatestAlertDialog().isShowing());
        assertNull(shadowOf(app).getNextStartedActivity());
    }
    @Test public void changedAppStopsUninstall() throws Exception {
        agree();
        simulatedDeep(new InstalledApp("com.sukisu.nova","SukiSU Nova",false,false,false,10101,2L));
        tap("Known apps");
        get("com.sukisu.nova");
        String action=find(root,"Uninstall SukiSU")!=null?"Uninstall SukiSU":"Settings for SukiSU";
        tap(action);
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        tap(action);
        confirm(true);
        assertTrue(getLatestAlertDialog().isShowing());
        assertNull(shadowOf(app).getNextStartedActivity());
    }

    @Test public void fileManagerPermissionIsOnlyAClue() throws Exception {
        agree();
        simulatedDeep(new InstalledApp("example.files","Files",false,false,true,10101,2L));
        tap("Known apps");
        get("Possible matches");
        get("Declares ACCESS_SUPERUSER");
        assertNull(find(root,"Uninstall app"));
        assertNull(find(root,"Review in settings"));
        assertNull(find(root,"Review removal"));
        tap("Back to results");
        get("Review file matches");
    }

    @Test public void installersWithoutInstalledApp() throws Exception {
        agree();
        List<Download> files = new ArrayList<>();
        for (int i = 0; i < 4; ++i)
            files.add(new Download("Download/sample"+i+".apk","com.sukisu.nova","digest",10L,30L));
        List<Finding> ids = new ArrayList<>();
        for (String id : ResultKt.getApps().keySet()) ids.add(ResultKt.packageFinding(id,Result.NO));
        DeepReport deep = new DeepReport(new AppList(Collections.emptyList(),false),
            Collections.singletonList(new Folder("/data/adb",Collections.emptyList(),false)),
            new Shared(files,17,true),false);
        ScanReport r = new ScanReport(ResultKt.rootUnknown("No grant"),ids,Collections.emptyList(),false,Collections.emptyMap(),deep);
        Field f=MainActivity.class.getDeclaredField("report");
        f.setAccessible(true);
        f.set(app,r);
        Method render=MainActivity.class.getDeclaredMethod("render",ScanReport.class);
        render.setAccessible(true);
        render.invoke(app,r);
        idle();
        get("Installer files found");
        get("Root access   ·   Could not check");
        get("Known apps   ·   Not found");
        get("System files   ·   Could not check");
        get("Shared files   ·   Found");
        get("SukiSU Nova × 4");
        assertNull(find(root,"Review apps (0)"));
        assertNull(find(root,"0 found"));
        tap("Review shared files");
        get("SukiSU Nova   ·   4 installers");
        tap("Delete installer");
        confirm(false);
        get("Download/sample0.apk");
        app.onBackPressed();
        get("Scan results");
    }
    @Test public void oldRevisionAndFileGrantDoNotAuthorizeScan() {
        controller.pause().stop().destroy();
        prefs.edit().putInt("terms",2).commit();
        launch();
        agree();
        assertNull(find(root,"Use existing root"));
        tap("Scan options");
        tap("Allow files access");
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        app.onActivityResult(31,0,null);
        assertFalse(((CheckBox)get("Check shared files")).isChecked());
        assertFalse(((CheckBox)get("Use existing root")).isChecked());
        get("Access is still off");
        assertNull(find(root,"Scan results"));
    }
}
