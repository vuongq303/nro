using System;
using System.Collections.Generic;
using System.Threading;
using UnityEngine;

namespace Game1
{
    public class Sound
    {
        private const int MaxPendingRequests = 64;
        private const int RequestsPerUpdate = 16;
        private static readonly Queue<Action> pending = new Queue<Action>();
        private static string[] clipPaths;
        private static bool[] attemptedLoads;

        public static bool isSound = true;

        public static bool isNotPlay;

        public static bool stopAll;

        public static AudioSource SoundRun;

        public static AudioSource SoundBGLoop;

        public static AudioClip[] music;

        public static sbyte MBClick = 1;

        public static sbyte MTone = 2;

        public static sbyte MSanzu = 3;

        public static sbyte MChakumi = 4;

        public static sbyte MChai = 5;

        public static sbyte MOshin = 6;

        public static sbyte MEchigo = 7;

        public static sbyte MKojin = 8;

        public static sbyte MHaruna = 9;

        public static sbyte MHirosaki = 10;

        public static sbyte MOokaza = 11;

        public static sbyte MGiotuyet = 12;

        public static sbyte MHangdong = 13;

        public static sbyte MDeKeu = 14;

        public static sbyte MChimKeu = 15;

        public static sbyte MBuocChan = 16;

        public static sbyte MNuocChay = 17;

        public static sbyte MBomMau = 18;

        public static sbyte MKiemGo = 19;

        public static sbyte MKiem = 20;

        public static sbyte MTieu = 21;

        public static sbyte MKunai = 22;

        public static sbyte MCung = 23;

        public static sbyte MDao = 24;

        public static sbyte MQuat = 25;

        public static sbyte MCung2 = 26;

        public static sbyte MTieu2 = 27;

        public static sbyte MTieu3 = 28;

        public static sbyte MKiem2 = 29;

        public static sbyte MKiem3 = 30;

        public static sbyte MDao2 = 31;

        public static sbyte MDao3 = 32;

        public static sbyte MCung3 = 33;

        public static int l1;

        public static void init()
        {
            dispatch(ensureAudioSources);
        }

        private static void ensureAudioSources()
        {
            if (SoundRun != null && SoundBGLoop != null)
            {
                return;
            }
            GameObject audioPlayer = new GameObject("Audio Player");
            audioPlayer.transform.position = Vector3.zero;
            if (UnityEngine.Object.FindObjectOfType<AudioListener>() == null)
            {
                audioPlayer.AddComponent<AudioListener>();
            }
            SoundRun = audioPlayer.AddComponent<AudioSource>();
            SoundBGLoop = audioPlayer.AddComponent<AudioSource>();
        }

        public static void init(int[] musicID, int[] sID)
        {
            dispatch(() =>
            {
                ensureAudioSources();
                if (music != null)
                {
                    return;
                }
                l1 = musicID.Length;
                music = new AudioClip[musicID.Length + sID.Length];
                clipPaths = new string[music.Length];
                attemptedLoads = new bool[music.Length];
                for (int i = 0; i < clipPaths.Length; i++)
                {
                    clipPaths[i] = Main.res + (i >= l1 ? "/sound/" + (i - l1) : "/music/" + i);
                }
            });
        }

        public static void update()
        {
            for (int i = 0; i < RequestsPerUpdate; i++)
            {
                Action request;
                lock (pending)
                {
                    if (pending.Count == 0)
                    {
                        return;
                    }
                    request = pending.Dequeue();
                }
                request();
            }
        }

        private static void dispatch(Action request)
        {
            if (Main.mainThreadName != null && Thread.CurrentThread.Name == Main.mainThreadName)
            {
                request();
                return;
            }
            lock (pending)
            {
                if (pending.Count < MaxPendingRequests)
                {
                    pending.Enqueue(request);
                }
            }
        }

        private static bool validClip(int id)
        {
            return music != null && id >= 0 && id < music.Length;
        }

        private static AudioClip getClip(int id)
        {
            if (!validClip(id))
            {
                return null;
            }
            if (!attemptedLoads[id] && !string.IsNullOrEmpty(clipPaths[id]))
            {
                attemptedLoads[id] = true;
                music[id] = Resources.Load<AudioClip>(clipPaths[id]);
            }
            return music[id];
        }

        public static void playSound(int id, float volume)
        {
            // Calculate the offset after any queued initialization has completed.
            dispatch(() => startClip(volume, id + l1));
        }

        public static void playSound1(int id, float volume)
        {
            play(id, volume);
        }

        public static void getAssetSoundFile(string fileName, int pos)
        {
            load(Main.res + fileName, pos);
        }

        public static void stopAllz()
        {
            dispatch(() =>
            {
                if (SoundRun != null)
                {
                    SoundRun.Stop();
                }
                if (SoundBGLoop != null)
                {
                    SoundBGLoop.Stop();
                }
            });
        }

        public static void play(int id, float volume)
        {
            start(volume, id);
        }

        public static bool isPlayingSound()
        {
            return (SoundRun != null && SoundRun.isPlaying) || (SoundBGLoop != null && SoundBGLoop.isPlaying);
        }

        public static void playMus(int type, float volume, bool loop)
        {
            dispatch(() => startBackground(type, Mathf.Max(0.01f, volume - 0.3f), loop));
        }

        public static void playSoundBGLoop(int id, float volume)
        {
            dispatch(() => startBackground(id, volume, true));
        }

        private static void startBackground(int id, float volume, bool loop)
        {
            if (isNotPlay || !GameCanvas.isPlaySound)
            {
                return;
            }
            if (id == SoundMn.AIR_SHIP)
            {
                startClip(volume + 0.2f, id);
                return;
            }
            AudioClip clip = getClip(id);
            if (SoundBGLoop == null || clip == null || (SoundBGLoop.isPlaying && SoundBGLoop.clip == clip))
            {
                return;
            }
            SoundBGLoop.loop = loop;
            SoundBGLoop.clip = clip;
            SoundBGLoop.volume = volume;
            SoundBGLoop.Play();
        }

        public static void sTopSoundBG(int id)
        {
            dispatch(() =>
            {
                if (SoundBGLoop != null)
                {
                    SoundBGLoop.Stop();
                }
            });
        }

        public static bool isPlayingSoundBG(int id)
        {
            return SoundBGLoop != null && SoundBGLoop.isPlaying;
        }

        public static void load(string filename, int pos)
        {
            dispatch(() =>
            {
                if (validClip(pos))
                {
                    clipPaths[pos] = filename;
                    attemptedLoads[pos] = false;
                    music[pos] = null;
                }
            });
        }

        public static void start(float volume, int pos)
        {
            dispatch(() => startClip(volume, pos));
        }

        private static void startClip(float volume, int pos)
        {
            if (isNotPlay || !GameCanvas.isPlaySound || SoundRun == null)
            {
                return;
            }
            AudioClip clip = getClip(pos);
            if (clip != null)
            {
                SoundRun.PlayOneShot(clip, volume);
            }
        }

        public static void stop(int pos)
        {
            dispatch(() =>
            {
                if (validClip(pos) && SoundRun != null)
                {
                    SoundRun.Stop();
                }
            });
        }
    }
}
