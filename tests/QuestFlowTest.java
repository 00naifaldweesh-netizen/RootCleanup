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
        } else assertTrue(v.performClick());
        idle();
    }
    private void agree() {
        get("Beta Terms of Service");
        assertFalse(get("Agree and continue").isEnabled());
        tap("I have read");
        tap("Agree and continue");
        get("Request root scan");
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
        assertNull(find(root,"Scan without root"));
        assertNull(find(root,"Request root scan"));
        tap("Decline and exit");
        assertTrue(app.isFinishing());
        assertTrue(prefs.getAll().isEmpty());
    }
    @Test public void termsAndCancellation() {
        agree();
        tap("Request root scan");
        confirm(false);
        get("Scan without root");
        assertNull(find(root,"Start guided cleanup"));
        controller.pause().stop().destroy();
        launch();
        get("Scan without root");
        tap("Review beta terms");
        tap("Withdraw agreement");
        confirm(true);
        assertTrue(prefs.getAll().isEmpty());
        assertTrue(app.isFinishing());
    }
    @Test public void limitedScanAndCompare() throws Exception {
        agree();
        Settings.Global.putInt(app.getContentResolver(),Settings.Global.BOOT_COUNT,23);
        tap("Scan without root");
        waitFor("Scan results");
        assertNull(find(root,"Start guided cleanup"));
        tap("View all checks");
        get("Root apps");
        get("Tiramisu");
        tap("Back to results");
        tap("Save for comparison");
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
        tap("I reviewed these");
        get("Request restart");
        tap("Request restart");
        confirm(false);
        assertNull(find(root,"Restart requested"));
        tap("Open Tiramisu");
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        String remove = find(root,"Uninstall Tiramisu")!=null ? "Uninstall Tiramisu" : "Settings for Tiramisu";
        tap(remove);
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        tap("End guide");
        get("Scan results");
        assertNull(find(root,"Request restart"));
    }

    @Test public void previousTermsInvalidated() {
        controller.pause().stop().destroy();
        prefs.edit().putInt("terms",FlowKt.TERMS_REVISION+1).commit();
        launch();
        get("Beta Terms of Service");
        assertNull(find(root,"Request root scan"));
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
        get("Scan incomplete");
        tap("Permissions & log");
        AlertDialog d=getLatestAlertDialog();
        assertTrue(d.isShowing());
        assertNotNull(find(d.getWindow().getDecorView(),"Root access • Could not check"));
    }
    @Test public void deepConsentAndOffByDefault() throws Exception {
        agree();
        tap("Choose scan options");
        assertFalse(((CheckBox)get("Use existing root")).isChecked());
        assertFalse(((CheckBox)get("Include shared storage")).isChecked());
        tap("Use existing root");
        tap("Review and scan");
        confirm(false);
        get("Review and scan");
        assertNull(find(root,"Scan results"));
        tap("Use existing root");
        tap("Review and scan");
        confirm(true);
        waitFor("Scan results");
        get("Checked without root");
        tap("Browse all apps");
        tap("Search all apps");
        tap("Back to results");
        tap("Review folders");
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
        tap("Review apps");
        get("Read-only");
        assertNull(find(root,"Uninstall app"));
        assertNull(find(root,"Review in settings"));
        tap("Back to results");
        tap("Review shared files");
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
        simulatedDeep(new InstalledApp("missing.app","Magisk client",false,false,false,10101,2L));
        tap("Review apps");
        get("App name contains");
        String action=find(root,"Uninstall app")!=null?"Uninstall app":"Review in settings";
        tap(action);
        confirm(false);
        assertNull(shadowOf(app).getNextStartedActivity());
        tap(action);
        confirm(true);
        assertTrue(getLatestAlertDialog().isShowing());
        assertNull(shadowOf(app).getNextStartedActivity());
    }
}
