// Native Windows launcher for the HYF License QR Generator.
// Starts the bundled Java runtime (runtime\bin\javaw.exe) with app\HyfLicenseQR.jar, so no Java install is needed.
// Built by tools/licenseqr/build.sh with the .NET Framework compiler that ships with Windows (csc.exe).
using System;
using System.Diagnostics;
using System.IO;
using System.Windows.Forms;

[assembly: System.Reflection.AssemblyTitle("HYF License QR Generator")]
[assembly: System.Reflection.AssemblyProduct("High-Yield Farming")]
[assembly: System.Reflection.AssemblyVersion("1.0.0.0")]

static class Launcher
{
    [STAThread]
    static int Main(string[] args)
    {
        string dir = AppDomain.CurrentDomain.BaseDirectory;
        string javaw = Path.Combine(dir, "runtime", "bin", "javaw.exe");
        string jar = Path.Combine(dir, "app", "HyfLicenseQR.jar");
        if (!File.Exists(javaw) || !File.Exists(jar))
        {
            MessageBox.Show("The program files are incomplete.\n\nKeep HyfLicenseQR.exe together with its 'app' and 'runtime' folders.\nMissing: "
                + (File.Exists(javaw) ? jar : javaw), "HYF License QR Generator", MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }
        var psi = new ProcessStartInfo(javaw, "-jar \"" + jar + "\"");
        psi.UseShellExecute = false;
        psi.WorkingDirectory = dir;
        try
        {
            Process.Start(psi);
            return 0;
        }
        catch (Exception e)
        {
            MessageBox.Show("Could not start: " + e.Message, "HYF License QR Generator", MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }
    }
}
