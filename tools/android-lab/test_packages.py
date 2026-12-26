"""Run the production Space snapshot, module refresh and APK checks on a JVM."""
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path


CORE = Path(__file__).resolve().parents[2] / 'Bcore/src/main/java/top/niunaijun/blackbox'
PM = CORE / 'core/system/pm'


def method(file, header):
    text = (PM / file).read_text()
    start = text.index(header)
    return text[start:text.index('\n    }', start) + 6]


class Packages(unittest.TestCase):
    def test_snapshot_and_modules(self):
        snapshot = method('BPackageManagerService.java', 'public String[] getInstalledPackageNames(')
        paths = method('Settings.java', 'static void refreshCodePaths(')
        code = """
import java.util.*;
class SpaceCheck {
    static class Users { boolean exists(int id) { return id == 0 || id == 7; } }
    final Users sUserManager = new Users();
    static class BPackageSettings {
        int user;
        BPackageSettings(int id) { user = id; }
        boolean getInstalled(int id) { return id == user; }
    }
    final Map<String, BPackageSettings> mPackages = new HashMap<>();
    static class ApplicationInfo {
        String[] splitSourceDirs, splitPublicSourceDirs, splitNames;
        String nativeLibraryDir, dataDir;
    }
    static class Build {
        static class VERSION { static int SDK_INT = 36; }
        static class VERSION_CODES { static int O = 26; }
    }
""" + snapshot + "\n" + paths + """
    public static void main(String[] args) {
        SpaceCheck s = new SpaceCheck();
        assert s.getInstalledPackageNames(7).length == 0;
        for (int i = 0; i < 500; i++) s.mPackages.put("app." + i, new BPackageSettings(i % 2 * 7));
        s.mPackages.put("com.google.android.gsf", new BPackageSettings(7));
        assert s.getInstalledPackageNames(-1).length == 0;
        String[] seven = s.getInstalledPackageNames(7);
        Set<String> apps = new HashSet<>(Arrays.asList(seven));
        assert apps.size() == 251 && apps.contains("com.google.android.gsf");
        assert s.getInstalledPackageNames(0).length == 250;
        for (int i = 0; i < 500; i++) assert apps.contains("app." + i) == (i % 2 == 1);
        s.mPackages.clear();
        assert seven.length == 251 && s.getInstalledPackageNames(7).length == 0;
        ApplicationInfo copy = new ApplicationInfo(), host = new ApplicationInfo();
        copy.dataDir = "space";
        copy.splitSourceDirs = new String[]{"obsolete.apk"};
        host.splitNames = new String[]{"a","b"};
        host.splitSourceDirs = new String[]{"v2-a.apk","v2-b.apk"};
        host.splitPublicSourceDirs = new String[]{"public-a.apk","public-b.apk"};
        host.nativeLibraryDir = "v2-libs";
        refreshCodePaths(copy, host);
        assert Arrays.equals(host.splitSourceDirs, copy.splitSourceDirs);
        assert Arrays.equals(host.splitPublicSourceDirs, copy.splitPublicSourceDirs);
        assert Arrays.equals(host.splitNames, copy.splitNames);
        assert "v2-libs".equals(copy.nativeLibraryDir) && "space".equals(copy.dataDir);
        refreshCodePaths(copy, new ApplicationInfo());
        assert copy.splitSourceDirs == null && copy.splitPublicSourceDirs == null && copy.splitNames == null;
        Build.VERSION.SDK_INT = 24;
        refreshCodePaths(copy, host);
        assert copy.splitNames == null && copy.splitSourceDirs.length == 2;
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            (Path(directory) / 'SpaceCheck.java').write_text(code)
            subprocess.run(['javac', 'SpaceCheck.java'], cwd=directory, check=True)
            subprocess.run(['java', '-ea', 'SpaceCheck'], cwd=directory, check=True)

    def test_apk_cache_updates(self):
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            (folder / 'BlackBoxCore.java').write_text("""
package top.niunaijun.blackbox;
public class BlackBoxCore { public static boolean is64Bit() { return true; } }
""")
            (folder / 'TestApk.java').write_text("""
import java.io.File;
import top.niunaijun.blackbox.utils.AbiUtils;
class TestApk {
    public static void main(String[] args) throws Exception {
        File apk = new File("check.apk");
        for (int i=0; i<5; i++) {
            java.nio.file.Files.copy(new File(i+".zip").toPath(), apk.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            for (int j=0; j<3; j++) assert AbiUtils.isSupport(apk) == (i != 1 && i != 4);
        }
    }
}
""")
            arms = ('arm64-v8a', 'armeabi-v7a')
            for index, abis in enumerate([[], arms[1:], arms, arms[:1], ['armeabi']]):
                with zipfile.ZipFile(folder / f'{index}.zip', 'w') as archive:
                    for abi in abis:
                        archive.writestr(f'lib/{abi}/libsample.so', b'x' * (index * 75))
            subprocess.run(['javac', '-d', '.', 'BlackBoxCore.java', str(CORE / 'utils/AbiUtils.java'),
                            'TestApk.java'], cwd=directory, check=True)
            subprocess.run(['java', '-ea', 'TestApk'], cwd=directory, check=True)
