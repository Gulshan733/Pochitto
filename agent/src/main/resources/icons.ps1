# Saves the Windows icon of each app in a list, as PNG. Lines: <app id><TAB><output file>
param([string]$List)
Add-Type -AssemblyName System.Drawing
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @"
using System; using System.Drawing; using System.Drawing.Imaging; using System.Runtime.InteropServices;
public static class DeckIcon {
  [StructLayout(LayoutKind.Sequential)] public struct SIZE { public int cx, cy; }
  [ComImport, Guid("bcc18b79-ba16-442f-80c4-8a59c30c463b"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  public interface IFactory { [PreserveSig] int GetImage(SIZE size, int flags, out IntPtr hbm); }
  [DllImport("shell32.dll", CharSet=CharSet.Unicode, PreserveSig=false)]
  static extern void SHCreateItemFromParsingName(string path, IntPtr pbc, [MarshalAs(UnmanagedType.LPStruct)] Guid riid, [MarshalAs(UnmanagedType.Interface)] out IFactory item);
  [StructLayout(LayoutKind.Sequential)] struct HEADER { public int size, width, height; public short planes, bits; public int compression, imageSize, x, y, used, important, m1, m2, m3; }
  [DllImport("gdi32.dll")] static extern int GetDIBits(IntPtr dc, IntPtr hbm, uint start, uint lines, byte[] data, ref HEADER info, uint usage);
  [DllImport("user32.dll")] static extern IntPtr GetDC(IntPtr h);
  [DllImport("user32.dll")] static extern int ReleaseDC(IntPtr h, IntPtr dc);
  [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr o);
  public static void Save(string appId, string file) {
    IFactory factory;
    SHCreateItemFromParsingName("shell:AppsFolder\\" + appId, IntPtr.Zero, typeof(IFactory).GUID, out factory);
    SIZE size; size.cx = 128; size.cy = 128; IntPtr hbm;
    int hr = factory.GetImage(size, 0x4, out hbm);
    if (hr != 0) Marshal.ThrowExceptionForHR(hr);
    int w, h;
    using (var probe = Image.FromHbitmap(hbm)) { w = probe.Width; h = probe.Height; }
    var info = new HEADER { size = 40, width = w, height = -h, planes = 1, bits = 32 };
    var data = new byte[w * h * 4];
    IntPtr dc = GetDC(IntPtr.Zero);
    GetDIBits(dc, hbm, 0, (uint)h, data, ref info, 0);
    ReleaseDC(IntPtr.Zero, dc); DeleteObject(hbm);
    bool alpha = false;
    for (int i = 3; i < data.Length; i += 4) if (data[i] != 0) { alpha = true; break; }
    if (!alpha) for (int i = 3; i < data.Length; i += 4) data[i] = 255;
    using (var bmp = new Bitmap(w, h, PixelFormat.Format32bppPArgb)) {
      var locked = bmp.LockBits(new Rectangle(0, 0, w, h), ImageLockMode.WriteOnly, PixelFormat.Format32bppPArgb);
      Marshal.Copy(data, 0, locked.Scan0, data.Length);
      bmp.UnlockBits(locked);
      bmp.Save(file, ImageFormat.Png);
    }
  }
}
"@
foreach ($line in Get-Content -LiteralPath $List -Encoding UTF8) {
  $id, $out = $line -split "`t"
  try { [DeckIcon]::Save($id, $out) } catch { Write-Output "no icon for $id" }
}
