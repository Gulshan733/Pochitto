# Volume, microphone and "now playing" for Pochitto. Reads one command per line, answers one line of JSON.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8

Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Runtime.InteropServices;

namespace Pochitto {
  [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class EnumeratorCom {}

  [Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IMMDeviceEnumerator {
    [PreserveSig] int EnumAudioEndpoints(int flow, int states, out IMMDeviceCollection devices);
    [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out IMMDevice device);
  }
  [Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IMMDeviceCollection {
    [PreserveSig] int GetCount(out int count);
    [PreserveSig] int Item(int index, out IMMDevice device);
  }
  [Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IMMDevice {
    [PreserveSig] int Activate(ref Guid iid, int context, IntPtr args, [MarshalAs(UnmanagedType.IUnknown)] out object result);
  }
  [Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IAudioEndpointVolume {
    int RegisterControlChangeNotify(IntPtr a); int UnregisterControlChangeNotify(IntPtr a); int GetChannelCount(out int count);
    int SetMasterVolumeLevel(float db, ref Guid context);
    [PreserveSig] int SetMasterVolumeLevelScalar(float level, ref Guid context);
    int GetMasterVolumeLevel(out float db);
    [PreserveSig] int GetMasterVolumeLevelScalar(out float level);
    int SetChannelVolumeLevel(int channel, float db, ref Guid context); int SetChannelVolumeLevelScalar(int channel, float level, ref Guid context);
    int GetChannelVolumeLevel(int channel, out float db); int GetChannelVolumeLevelScalar(int channel, out float level);
    [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool mute, ref Guid context);
    [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool mute);
  }
  [Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IAudioSessionManager2 {
    int GetAudioSessionControl(IntPtr guid, int flags, out IntPtr control); int GetSimpleAudioVolume(IntPtr guid, int flags, out IntPtr volume);
    [PreserveSig] int GetSessionEnumerator(out IAudioSessionEnumerator sessions);
  }
  [Guid("E2F5BB11-0570-40CA-ACDD-3AA01277DEE8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IAudioSessionEnumerator {
    [PreserveSig] int GetCount(out int count);
    [PreserveSig] int GetSession(int index, [MarshalAs(UnmanagedType.IUnknown)] out object session);
  }
  [Guid("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface IAudioSessionControl2 {
    int GetState(out int state); int GetDisplayName(out IntPtr name); int SetDisplayName(IntPtr name, IntPtr context);
    int GetIconPath(out IntPtr path); int SetIconPath(IntPtr path, IntPtr context); int GetGroupingParam(out Guid group);
    int SetGroupingParam(IntPtr group, IntPtr context); int RegisterAudioSessionNotification(IntPtr a); int UnregisterAudioSessionNotification(IntPtr a);
    int GetSessionIdentifier(out IntPtr id); int GetSessionInstanceIdentifier(out IntPtr id);
    [PreserveSig] int GetProcessId(out uint process);
  }
  [Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  interface ISimpleAudioVolume {
    [PreserveSig] int SetMasterVolume(float level, ref Guid context);
    [PreserveSig] int GetMasterVolume(out float level);
    [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool mute, ref Guid context);
  }

  public static class Audio {
    static IMMDeviceEnumerator Devices() { return (IMMDeviceEnumerator)new EnumeratorCom(); }

    // flow 0 is the speaker, 1 the microphone. Null when the PC has none.
    static IAudioEndpointVolume Endpoint(int flow) {
      IMMDevice device; object result; Guid iid = typeof(IAudioEndpointVolume).GUID;
      if (Devices().GetDefaultAudioEndpoint(flow, flow == 1 ? 2 : 1, out device) != 0) return null;
      if (device.Activate(ref iid, 23, IntPtr.Zero, out result) != 0) return null;
      return (IAudioEndpointVolume)result;
    }

    public static int[] Get(int flow) {
      var volume = Endpoint(flow); if (volume == null) return null;
      float level; bool mute; volume.GetMasterVolumeLevelScalar(out level); volume.GetMute(out mute);
      return new[] { (int)Math.Round(level * 100), mute ? 1 : 0 };
    }

    public static void Set(int flow, int percent) {
      var volume = Endpoint(flow); if (volume == null) return;
      Guid context = Guid.Empty;
      volume.SetMasterVolumeLevelScalar(percent / 100f, ref context);
      if (percent > 0) volume.SetMute(false, ref context);
    }

    // The volume sliders, on any output, of programs whose name fits the music app's id.
    static List<ISimpleAudioVolume> Sessions(string appId) {
      var found = new List<ISimpleAudioVolume>();
      IMMDeviceCollection devices; int count;
      if (Devices().EnumAudioEndpoints(0, 1, out devices) != 0) return found;
      devices.GetCount(out count);
      for (int d = 0; d < count; d++) {
        IMMDevice device; object result; Guid iid = typeof(IAudioSessionManager2).GUID;
        if (devices.Item(d, out device) != 0 || device.Activate(ref iid, 23, IntPtr.Zero, out result) != 0) continue;
        IAudioSessionEnumerator sessions; int n;
        if (((IAudioSessionManager2)result).GetSessionEnumerator(out sessions) != 0) continue;
        sessions.GetCount(out n);
        for (int i = 0; i < n; i++) {
          object session; uint process;
          if (sessions.GetSession(i, out session) != 0) continue;
          ((IAudioSessionControl2)session).GetProcessId(out process);
          if (process == 0) continue;
          string name;
          try { name = Process.GetProcessById((int)process).ProcessName.ToLowerInvariant(); } catch { continue; }
          if (appId.Contains(name)) found.Add((ISimpleAudioVolume)session);
        }
      }
      return found;
    }

    public static int GetApp(string appId) {
      var sessions = Sessions(appId); if (sessions.Count == 0) return -1;
      float level; sessions[0].GetMasterVolume(out level);
      return (int)Math.Round(level * 100);
    }

    public static void SetApp(string appId, int percent) {
      Guid context = Guid.Empty;
      foreach (var session in Sessions(appId)) {
        session.SetMasterVolume(percent / 100f, ref context);
        if (percent > 0) session.SetMute(false, ref context);
      }
    }
  }
}
'@

# Windows' own "now playing" list: Spotify, browsers and most players report to it.
$manager = $null
try {
  Add-Type -AssemblyName System.Runtime.WindowsRuntime
  $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
  function Await($operation, $type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if (-not $task.Wait(2000)) { throw 'timed out' }
    $task.Result
  }
  $null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
  $null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
  $manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
} catch { [Console]::Error.WriteLine("Now playing is unavailable: $_") }

function Get-Session { if ($manager) { $manager.GetCurrentSession() } }
function Get-Properties($session) {
  Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
}

# The program whose slider the "music" knob moves.
function Get-MusicApp {
  $session = Get-Session
  if ($session) { return $session.SourceAppUserModelId.ToLowerInvariant() }
  return 'spotify'
}

function Get-State {
  $speaker = [Pochitto.Audio]::Get(0)
  $mic = [Pochitto.Audio]::Get(1)
  $app = Get-MusicApp
  $music = [Pochitto.Audio]::GetApp($app)
  $state = @{ speaker = $null; mic = $null; music = $null; media = $null }
  if ($speaker) { $state.speaker = @{ level = $speaker[0]; muted = [bool]$speaker[1] } }
  if ($mic) { $state.mic = @{ level = $mic[0]; muted = [bool]$mic[1] } }
  if ($music -ge 0) { $state.music = @{ level = $music; muted = $false } }
  try {
    $session = Get-Session
    if ($session) {
      $p = Get-Properties $session
      $playing = "$($session.GetPlaybackInfo().PlaybackStatus)" -eq 'Playing'
      $line = $session.GetTimelineProperties()
      $position = $line.Position.TotalSeconds
      if ($playing -and $line.LastUpdatedTime.Year -gt 2000) { $position += ([DateTimeOffset]::Now - $line.LastUpdatedTime).TotalSeconds }
      $duration = $line.EndTime.TotalSeconds
      if ($p.Title) {
        $state.media = @{ title = $p.Title; artist = $p.Artist; app = $session.SourceAppUserModelId; playing = $playing
          position = [int][Math]::Max(0, [Math]::Min($position, $duration)); duration = [int]$duration }
      }
    }
  } catch { }
  $state
}

function Get-Art {
  try {
    $session = Get-Session
    $thumbnail = (Get-Properties $session).Thumbnail
    $stream = Await ($thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    $reader = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
    $memory = New-Object IO.MemoryStream
    $reader.CopyTo($memory)
    if ($memory.Length -gt 2000000) { return @{ art = $null } }
    @{ art = [Convert]::ToBase64String($memory.ToArray()) }
  } catch { @{ art = $null } }
}

while ($null -ne ($command = [Console]::In.ReadLine())) {
  try {
    $parts = $command.Split(' ')
    if ($parts[0] -eq 'set') {
      $percent = [Math]::Max(0, [Math]::Min(100, [int]$parts[2]))
      switch ($parts[1]) {
        'speaker' { [Pochitto.Audio]::Set(0, $percent) }
        'mic' { [Pochitto.Audio]::Set(1, $percent) }
        'music' { [Pochitto.Audio]::SetApp((Get-MusicApp), $percent) }
      }
      $reply = @{ ok = $true }
    } elseif ($parts[0] -eq 'art') { $reply = Get-Art }
    else { $reply = Get-State }
  } catch { $reply = @{ error = "$_" } }
  [Console]::Out.WriteLine((ConvertTo-Json -Compress -Depth 4 $reply))
}
