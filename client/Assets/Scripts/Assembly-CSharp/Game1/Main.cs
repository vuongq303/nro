using System;
using System.Threading;
using UnityEngine;

namespace Game1
{
	public class Main : MonoBehaviour
	{
        private void Awake()
        {
            if (main != null && main != this)
            {
                enabled = false;
                Destroy(gameObject);
                return;
            }
            main = this;
            DontDestroyOnLoad(gameObject);
            Application.lowMemory += OnLowMemory;
        }
        public static Main main;

		public static mGraphics g;

		public static GameMidlet midlet;

		public static string res = "res";

		public static string mainThreadName;

		public static bool started;

		public static bool isIpod;

		public static bool isIphone4;

		public static bool isPC;

		public static bool isWindowsPhone;

		public static bool isIPhone;

		public static bool IphoneVersionApp;

		public static string IMEI;

		public static int versionIp;

		public static int numberQuit = 1;

		public static int typeClient = 4;

		public const sbyte PC_VERSION = 4;

		public const sbyte IP_APPSTORE = 5;

		public const sbyte WINDOWSPHONE = 6;

		private int level;

		public const sbyte IP_JB = 3;

		private int count;

		private int fps;

		private int max;

		private int up;

		private int upmax;

		private long timefps;

		private long timeup;

		private bool isRun;

		private bool appPaused;

		private bool startupFailed;

		private AsyncOperation pendingMemoryCleanup;

		private bool memoryCleanupRequested;

		private double nextMemoryCleanup;

		public static int waitTick;

		public static int f;

		public static bool isMiniApp = true;

		private Vector2 lastMousePos;

		public static bool isCompactDevice = true;

		private void Start()
		{
			if (started)
			{
				return;
			}
			if (Thread.CurrentThread.Name == null)
			{
				Thread.CurrentThread.Name = "Main";
			}
			mainThreadName = Thread.CurrentThread.Name;
			isPC = Application.platform != RuntimePlatform.Android && Application.platform != RuntimePlatform.IPhonePlayer;
			isIPhone = (IphoneVersionApp = Application.platform == RuntimePlatform.IPhonePlayer || Application.platform == RuntimePlatform.Android);
			started = true;
			if (isPC && !isIPhone)
			{
				level = Rms.loadRMSInt("levelScreenKN");
				if (level == 1)
				{
					Screen.SetResolution(720, 320, fullscreen: false);
				}
				else
				{
					Screen.SetResolution(1024, 600, fullscreen: false);
				}
			}
			else if (isIPhone)
			{
				Screen.autorotateToPortrait = false;
				Screen.autorotateToPortraitUpsideDown = false;
				Screen.orientation = ScreenOrientation.AutoRotation;
				Screen.fullScreen = true;
				GameCanvas.isTouch = true;
			}
			ModFunc.GI().LoadGame();
		}

		private void SetInit()
		{
			base.enabled = true;
		}

		private void OnHideUnity(bool isGameShown)
		{
			if (!isGameShown)
			{
				Time.timeScale = 0f;
			}
			else
			{
				Time.timeScale = 1f;
			}
		}

		private void Update()
		{
			if (appPaused || !isRun || GameMidlet.gameCanvas == null)
			{
				return;
			}
			if (fps == 0)
			{
				timefps = mSystem.currentTimeMillis();
			}
			else if (mSystem.currentTimeMillis() - timefps > 1000)
			{
				max = fps;
				fps = 0;
				timefps = mSystem.currentTimeMillis();
			}
			fps++;
			Session_ME.update();
			Session_ME2.update();
			Char.updateRemoteAiRender();
			updatePointerInput();
			if (memoryCleanupRequested && Time.realtimeSinceStartupAsDouble >= nextMemoryCleanup
				&& GameCanvas.currentScreen is GameScr && !Char.isLoadingMap && !GameCanvas.isLoading)
			{
				OnLowMemory();
			}
		}

		private void OnGUI()
		{
			if (appPaused)
			{
				return;
			}
			if (startupFailed)
			{
				GUI.Box(new Rect(0, Screen.height / 2f - 24f, Screen.width, 48f),
					"Không thể khởi động trò chơi. Vui lòng mở lại ứng dụng.");
				return;
			}
			if (!isRun)
			{
				return;
			}
			checkKeyboardInput();
			if (Event.current.type == EventType.Repaint)
			{
				if (GameMidlet.gameCanvas != null)
				{
					GameMidlet.gameCanvas.paint(g);
				}
				if (g != null)
				{
					g.reset();
				}
			}
		}

		public void setsizeChange()
		{
			if (!isRun)
			{
				Application.runInBackground = true;
				base.useGUILayout = false;
				bool isApplePhone = Application.platform == RuntimePlatform.IPhonePlayer;
				isCompactDevice = !isApplePhone || detectCompactDevice();
				ScaleGUI.initScaleGUI();
				IMEI = SystemInfo.deviceUniqueIdentifier;
				if (isPC && !isIPhone)
				{
					Screen.fullScreen = false;
				}
				if (isIPhone && !isPC)
				{
					Screen.fullScreen = true;
				}
				if (isPC)
				{
					typeClient = 4;
				}
				if (isWindowsPhone)
				{
					typeClient = 6;
				}
				if (isIPhone || IphoneVersionApp)
				{
					typeClient = 4;
				}
				if (isApplePhone && iPhoneSettings.generation == iPhoneGeneration.iPodTouch4Gen)
				{
					isIpod = true;
				}
				if (isApplePhone && iPhoneSettings.generation == iPhoneGeneration.iPhone4)
				{
					isIphone4 = true;
				}
				g = new mGraphics();
				midlet = new GameMidlet();
				TileMap.loadBg();
				Paint.loadbg();
				PopUp.loadBg();
				GameScr.loadBg();
				InfoMe.gI().loadCharId();
				Panel.loadBg();
				Menu.loadBg();
				Key.mapKeyPC();
				SoundMn.gI().loadSound(TileMap.mapID);
				g.CreateLineMaterial();
				nextMemoryCleanup = Time.realtimeSinceStartupAsDouble + 60;
				isRun = true;
			}
		}

		public static void setBackupIcloud(string path)
		{
		}

		public void doClearRMS()
		{
			if (isPC && Rms.loadRMSInt("lastZoomlevel") != mGraphics.zoomLevel)
			{
				Rms.saveRMSInt("lastZoomlevel", mGraphics.zoomLevel);
				Rms.saveRMSInt("levelScreenKN", level);
			}
		}

		public static void closeKeyBoard()
		{
			TouchScreenKeyboard keyboard = TField.kb;
			TField.kb = null;
			if (keyboard != null)
			{
				keyboard.active = false;
			}
		}

		
		private void FixedUpdate()
		{
			if (appPaused || startupFailed)
			{
				return;
			}
			Rms.update();
			count++;
			if (count >= 10)
			{
				if (up == 0)
				{
					timeup = mSystem.currentTimeMillis();
				}
				else if (mSystem.currentTimeMillis() - timeup > 1000)
				{
					upmax = up;
					up = 0;
					timeup = mSystem.currentTimeMillis();
				}
				up++;
				if (!isRun)
				{
					try
					{
						setsizeChange();
					}
					catch (Exception exception)
					{
						startupFailed = true;
						Debug.LogException(exception);
						return;
					}
				}
				ipKeyboard.update();
				if (GameMidlet.gameCanvas != null)
				{
					GameMidlet.gameCanvas.update();
				}
				Image.update();
				DataInputStream.update();
				f++;
				if (f > 8)
				{
					f = 0;
				}
			}
		}

		private void updatePointerInput()
		{
			GameCanvas canvas = GameMidlet.gameCanvas;
			Vector3 position = Input.mousePosition;
			float zoom = mGraphics.zoomLevel;
			int x = (int)(position.x / zoom);
			int y = (int)((Screen.height - position.y) / zoom) + mGraphics.addYWhenOpenKeyBoard;
			bool pressed = Input.GetMouseButtonDown(0);
			bool held = Input.GetMouseButton(0);
			bool released = Input.GetMouseButtonUp(0);
			if (pressed)
			{
				canvas.pointerPressed(x, y);
			}
			else if (held && (GameCanvas.px != x || GameCanvas.py != y))
			{
				canvas.pointerDragged(x, y);
			}
			if (released)
			{
				canvas.pointerReleased(x, y);
			}
			if (pressed || held || released)
			{
				lastMousePos.x = position.x / zoom;
				lastMousePos.y = position.y / zoom + mGraphics.addYWhenOpenKeyBoard;
			}
			if (isPC)
			{
				canvas.scrollMouse((int)(Input.mouseScrollDelta.y * 10f));
				canvas.pointerMouse(x, y - mGraphics.addYWhenOpenKeyBoard);
			}
		}

		private void checkKeyboardInput()
		{
			if (GameMidlet.gameCanvas == null)
			{
				return;
			}
			Event inputEvent = Event.current;
			if (inputEvent.type == EventType.KeyDown)
			{
				int num = MyKeyMap.map(inputEvent.keyCode);
				if (inputEvent.shift)
				{
					switch (inputEvent.keyCode)
					{
					case KeyCode.Alpha2:
						num = 64;
						break;
					case KeyCode.Minus:
						num = 95;
						break;
					}
				}
				if (num != 0)
				{
					GameMidlet.gameCanvas.keyPressedz(num);
				}
			}
			if (inputEvent.type == EventType.KeyUp)
			{
				int num2 = MyKeyMap.map(inputEvent.keyCode);
				if (num2 != 0)
				{
					GameMidlet.gameCanvas.keyReleasedz(num2);
				}
			}
		}

		private void OnApplicationQuit()
		{
			GameCanvas.bRun = false;
			if (isRun)
			{
				ModFunc.GI().StopSessionAutomation();
				CrackBallScr.isAutoCrackBall = false;
			}
			Session_ME.gI().close();
			Session_ME2.gI().close();
		}

		private void OnDestroy()
		{
			if (main == this)
			{
				Application.lowMemory -= OnLowMemory;
			}
		}

		private void OnLowMemory()
		{
			if (isRun && (pendingMemoryCleanup == null || pendingMemoryCleanup.isDone))
			{
				pendingMemoryCleanup = Resources.UnloadUnusedAssets();
				nextMemoryCleanup = Time.realtimeSinceStartupAsDouble + 60;
				memoryCleanupRequested = false;
			}
		}

		internal void RequestMemoryCleanup()
		{
			memoryCleanupRequested = true;
		}

		private void OnApplicationFocus(bool focused)
		{
			if (isPC && !focused)
			{
				resetInput();
			}
		}

		private void OnApplicationPause(bool paused)
		{
			if (!isIPhone || appPaused == paused)
			{
				return;
			}
			appPaused = paused;
			resetInput();
			if (paused)
			{
				GameCanvas.closeKeyBoard();
			}
			else if (GameMidlet.gameCanvas != null)
			{
				GameMidlet.gameCanvas.restartLoadingTimeout();
			}
		}

		private static void resetInput()
		{
			GameCanvas.clearAllPointerEvent();
			GameCanvas.clearKeyHold();
			GameCanvas.clearKeyPressed();
		}

		public static void exit()
		{
			Application.Quit();
		}

		public static bool detectCompactDevice()
		{
			if (iPhoneSettings.generation != iPhoneGeneration.iPhone && iPhoneSettings.generation != iPhoneGeneration.iPhone3G && iPhoneSettings.generation != iPhoneGeneration.iPodTouch1Gen)
			{
				return iPhoneSettings.generation != iPhoneGeneration.iPodTouch2Gen;
			}
			return false;
		}

		public static bool checkCanSendSMS()
		{
			if (iPhoneSettings.generation != iPhoneGeneration.iPhone3GS && iPhoneSettings.generation != iPhoneGeneration.iPhone4)
			{
				return iPhoneSettings.generation > iPhoneGeneration.iPodTouch4Gen;
			}
			return true;
		}
	}
}
