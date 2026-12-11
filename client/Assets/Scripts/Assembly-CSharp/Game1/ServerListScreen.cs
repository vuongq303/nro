using System;
using UnityEngine;

namespace Game1
{
	public class ServerListScreen : mScreen, IActionListener
	{
		public static string[] nameServer;

		public static string[] address;

		public static short[] port;

		public static int selected;

		public static bool isWait;

		public static sbyte[] language;

		private Command[] cmd;

		private int nCmdPlay;

		public static string keyDecryptString;

		public static Command cmdDeleteRMS;

		public const sbyte languageVersion = 2;

		public new int keyTouch = -1;

		public static bool stopDownload;

		public static string linkweb = Management.LinkWeb;

		public static int countDieConnect;

		public static bool waitToLogin;

		public static int tWaitToLogin;

		public static int ipSelect;

		public static int flagServer;

		public static bool bigOk;

		public static int percent;

		public static string strWait;

		public static int nBig;

		public static int nBg;

		public static int demPercent;

		public static int maxBg;

		public static bool isGetData = false;

		public static Command cmdDownload;

		private const float ResourceTimeoutSeconds = 30f;

		private float resourceDeadline;

		private bool resourceRequestSent;

		public string dataSize;

		public static int p;

		public static int testConnect;

		public static bool loadScreen;

		public static bool isAutoConect = true;

		public ServerListScreen()
		{
			int num = 4;
			if (num * 32 + 23 + 33 >= GameCanvas.w)
			{
				num--;
			}
			initCommand();
			if (!GameCanvas.isTouch)
			{
				selected = 0;
				processInput();
			}
			GameScr.loadCamera(fullmScreen: true, -1, -1);
			GameScr.cmx = 100;
			GameScr.cmy = 200;
		}

		public static void createDeleteRMS()
		{
/*			if (cmdDeleteRMS == null)
			{
				if (GameCanvas.serverScreen == null)
				{
					GameCanvas.serverScreen = new ServerListScreen();
				}
				cmdDeleteRMS = new Command(string.Empty, GameCanvas.serverScreen, 14, null);
				cmdDeleteRMS.x = GameCanvas.w - 78;
				cmdDeleteRMS.y = GameCanvas.h - 26;
			}*/
		}

		private void initCommand()
		{
			nCmdPlay = 0;
			string text = Rms.loadRMSString("acc");
			Rms.loadRMSString("pass");
			if (text == null)
			{
				if (Rms.loadRMS("userAo" + ipSelect) != null)
				{
					nCmdPlay = 1;
				}
			}
			else if (text.Equals(string.Empty))
			{
				if (Rms.loadRMS("userAo" + ipSelect) != null)
				{
					nCmdPlay = 1;
				}
			}
			else
			{
				nCmdPlay = 1;
			}
			cmd = new Command[(Main.isIPhone || mGraphics.zoomLevel <= 4) ? (4 + nCmdPlay) : (3 + nCmdPlay)];
			selected = Mathf.Clamp(selected, 0, cmd.Length - 1);
			int num = GameCanvas.hh - 15 * cmd.Length + 28;
			for (int i = 0; i < cmd.Length; i++)
			{
				switch (i)
				{
				case 0:
					cmd[0] = new Command(string.Empty, this, 3, null);
					if (text == null)
					{
						cmd[0].caption = mResources.playNew;
						if (Rms.loadRMS("userAo" + ipSelect) != null)
						{
							cmd[0].caption = mResources.choitiep;
						}
						break;
					}
					if (text.Equals(string.Empty))
					{
						cmd[0].caption = mResources.playNew;
						if (Rms.loadRMS("userAo" + ipSelect) != null)
						{
							cmd[0].caption = mResources.choitiep;
						}
						break;
					}
					cmd[0].caption = mResources.playAcc + ": " + ((!text.Contains(',')) ? text : "");
					if (cmd[0].caption.Length > 23)
					{
						cmd[0].caption = cmd[0].caption.Substring(0, 23);
						cmd[0].caption += "...";
					}
					break;
				case 1:
					if (nCmdPlay == 1)
					{
						cmd[1] = new Command(string.Empty, this, 10100, null);
						cmd[1].caption = mResources.playNew;
					}
					else
					{
						cmd[1] = new Command(mResources.change_account, this, 7, null);
					}
					break;
				case 2:
					if (nCmdPlay == 1)
					{
						cmd[2] = new Command(mResources.change_account, this, 7, null);
					}
					else
					{
						cmd[2] = new Command(string.Empty, this, 17, null);
					}
					break;
				case 3:
					if (nCmdPlay == 1)
					{
						cmd[3] = new Command(string.Empty, this, 17, null);
					}
					else
					{
						cmd[3] = new Command("Xóa dữ liệu", this, 8, null);
					}
					break;
				case 4:
					cmd[4] = new Command("Xóa dữ liệu", this, 8, null);
					break;
				}
				cmd[i].y = num;
				cmd[i].setType();
				cmd[i].x = (GameCanvas.w - cmd[i].w) / 2;
				num += 30;
			}
		}

		public static void doUpdateServer()
		{
			GameCanvas.msgdlg.setInfo("Đang tải cấu hình máy chủ", null, null, null);
			GameCanvas.msgdlg.show();
			string previousAddress = Management.GameServerAddress;
			Main.main.StartCoroutine(Management.LoadServerConfig(
				() =>
				{
					if (previousAddress != Management.GameServerAddress)
					{
						Session_ME.gI().clearSendingMessage();
						Session_ME2.gI().clearSendingMessage();
						Session_ME.gI().close();
						Session_ME2.gI().close();
					}
					GameCanvas.endDlg();
					LoadIP();
					GameCanvas.serverScreen.switchToMe();
				},
				GameCanvas.startOKDlg));
		}

		public static void ApplyServerConfig()
		{
			nameServer = new[] { Management.GameServerName };
			address = new[] { Management.GameServerAddress };
			port = new[] { Management.GameServerPort };
			language = new sbyte[] { 0 };
			ipSelect = 0;
			GameMidlet.IP = address[0];
			GameMidlet.PORT = port[0];
			mResources.loadLanguague(language[0]);
			LoginScr.serverName = nameServer[0];
		}

		public override void paint(mGraphics g)
		{
			if (!loadScreen)
			{
				g.setColor(0);
				g.fillRect(0, 0, GameCanvas.w, GameCanvas.h);
			}
			else
			{
				GameCanvas.paintBGGameScr(g);
			}
			int num = 2;
			mFont.tahoma_7_white.drawStringBorder(g, "v" + GameMidlet.VERSION + " (x" + mGraphics.zoomLevel + ")", GameCanvas.w - 2, num, 1, mFont.tahoma_7_grey);
			string empty = string.Empty;
			empty = ((testConnect != 0) ? (empty + nameServer[ipSelect] + " connected") : (empty + nameServer[ipSelect] + " disconnect"));
			if (mSystem.isTest)
			{
				mFont.tahoma_7_white.drawString(g, empty, GameCanvas.w - 2, num + 15 + 15, 1, mFont.tahoma_7_grey);
			}
			if (!isGetData || loadScreen)
			{
				if (mSystem.clientType == 1 && !GameCanvas.isTouch)
				{
					mFont.tahoma_7_white.drawStringBorder(g, linkweb, GameCanvas.w - 2, GameCanvas.h - 15, 1, mFont.tahoma_7_grey);
				}
				else
				{
					mFont.tahoma_7_white.drawStringBorder(g, linkweb, GameCanvas.w - 2, num + 10, 1, mFont.tahoma_7_grey);
				}
			}
			else
			{
				mFont.tahoma_7_white.drawStringBorder(g, linkweb, GameCanvas.w - 2, num + 10, 1, mFont.tahoma_7_grey);
			}
			_ = GameCanvas.w;
			if (cmdDeleteRMS != null)
			{
				mFont.tahoma_7_white.drawStringBorder(g, mResources.xoadulieu, GameCanvas.w - 2, GameCanvas.h - 15, 1, mFont.tahoma_7_grey);
			}
			if (GameCanvas.currentDialog == null)
			{
				if (!loadScreen)
				{
					if (!bigOk)
					{
						ModFunc.PaintLogoGif(g, GameCanvas.hw, GameCanvas.hh - 32, 3);
						if (!isGetData)
						{
							mFont.tahoma_7b_white.drawString(g, mResources.taidulieudechoi, GameCanvas.hw, GameCanvas.hh + 24, 2);
							cmdDownload?.paint(g);
						}
						else
						{
							cmdDownload?.paint(g);
							GameScr.paintOngMauPercent(GameScr.frBarPow20, GameScr.frBarPow21, GameScr.frBarPow22, GameCanvas.w / 2 - 50, GameCanvas.hh + 45, 100, 100f, g);
							GameScr.paintOngMauPercent(GameScr.frBarPow0, GameScr.frBarPow1, GameScr.frBarPow2, GameCanvas.w / 2 - 50, GameCanvas.hh + 45, 100, percent, g);
						}
					}
				}
				else
				{
					int num2 = GameCanvas.hh - 15 * cmd.Length - 15;
					if (num2 < 25)
					{
						num2 = 25;
					}
					if (ModFunc.imgLogoBig != null)
					{
						ModFunc.PaintLogoGif(g, GameCanvas.hw, num2, 3);
					}
					for (int i = 0; i < cmd.Length; i++)
					{
						cmd[i].paint(g);
					}
					g.setClip(0, 0, GameCanvas.w, GameCanvas.h);
					if (testConnect == -1)
					{
						if (GameCanvas.gameTick % 20 > 10)
						{
							g.drawRegion(GameScr.imgRoomStat, 0, 14, 7, 7, 0, (GameCanvas.w - mFont.tahoma_7b_dark.getWidth(cmd[2 + nCmdPlay].caption) >> 1) - 10, cmd[2 + nCmdPlay].y + 10, 0);
						}
					}
					else
					{
						g.drawRegion(GameScr.imgRoomStat, 0, testConnect * 7, 7, 7, 0, (GameCanvas.w - mFont.tahoma_7b_dark.getWidth(cmd[2 + nCmdPlay].caption) >> 1) - 10, cmd[2 + nCmdPlay].y + 9, 0);
					}
				}
			}
			base.paint(g);
		}

		public void selectServer()
		{
			flagServer = 100;
			GameCanvas.startWaitDlg(mResources.PLEASEWAIT);
			Session_ME.gI().close();
			GameMidlet.IP = address[ipSelect];
			GameMidlet.PORT = port[ipSelect];
			GameMidlet.LANGUAGE = language[ipSelect];
			Rms.saveRMSInt("svselect", ipSelect);
			if (language[ipSelect] != mResources.language)
			{
				mResources.loadLanguague(language[ipSelect]);
			}
			LoginScr.serverName = nameServer[ipSelect];
			initCommand();
			loadScreen = true;
			countDieConnect = 0;
			testConnect = -1;
			isAutoConect = true;
		}

		public override void update()
		{
			if (isGetData)
			{
				if (Time.realtimeSinceStartup >= resourceDeadline)
				{
					ResourceDownloadFailed();
					return;
				}
				if (!resourceRequestSent && testConnect == 2 && Session_ME.gI().isConnected())
				{
					resourceRequestSent = true;
					Service.gI().updateData();
					Service.gI().getResource(1, null);
				}
			}
			if (ModFunc.AutoLogin())
			{
				return;
			}
			if (waitToLogin)
			{
				tWaitToLogin++;
				if (tWaitToLogin == 50)
				{
					GameCanvas.serverScreen.selectServer();
				}
				if (tWaitToLogin == 100)
				{
					if (GameCanvas.loginScr == null)
					{
						GameCanvas.loginScr = new LoginScr();
					}
					GameCanvas.loginScr.doLogin();
					Service.gI().finishUpdate();
					waitToLogin = false;
				}
			}
			if (flagServer > 0)
			{
				flagServer--;
				if (flagServer == 0)
				{
					GameCanvas.endDlg();
				}
				if (testConnect == 2)
				{
					flagServer = 0;
					GameCanvas.endDlg();
				}
			}
			if (flagServer <= 0 && isAutoConect)
			{
				countDieConnect++;
				if (countDieConnect > 100000)
				{
					countDieConnect = 0;
				}
			}
			for (int i = 0; i < cmd.Length; i++)
			{
				if (i == selected)
				{
					cmd[i].isFocus = true;
				}
				else
				{
					cmd[i].isFocus = false;
				}
			}
			GameScr.cmx++;
			base.update();
			if (Char.isLoadingMap || !loadScreen || !isAutoConect || GameCanvas.currentScreen != this || testConnect == 2)
			{
				return;
			}
			if (countDieConnect < 5)
			{
				if (flagServer <= 0)
				{
					flagServer = 100;
					GameCanvas.startWaitDlg(mResources.PLEASEWAIT);
					GameCanvas.connect();
				}
			}
			else if (!Session_ME.gI().isConnected())
			{
				if (flagServer <= 0)
				{
					Command cmdYes = new Command(mResources.YES, GameCanvas.serverScreen, 18, null);
					Command cmdNo = new Command(mResources.NO, GameCanvas.serverScreen, 19, null);
					GameCanvas.startYesNoDlg(mResources.maychutathoacmatsong + ". " + mResources.confirmChangeServer, cmdYes, cmdNo);
					flagServer = 100;
				}
			}
			else if (flagServer <= 0)
			{
				countDieConnect = 0;
			}
		}

		private void processInput()
		{
			if (loadScreen)
			{
				center = new Command(string.Empty, this, cmd[selected].idAction, null);
			}
			else
			{
				center = cmdDownload;
			}
		}

		public static void updateDeleteData()
		{
			if (cmdDeleteRMS != null && cmdDeleteRMS.isPointerPressInside())
			{
				cmdDeleteRMS.performAction();
			}
		}

		public override void updateKey()
		{
			if (GameCanvas.isTouch)
			{
				updateDeleteData();
				if (!loadScreen)
				{
					if (cmdDownload != null && cmdDownload.isPointerPressInside())
					{
						cmdDownload.performAction();
					}
					base.updateKey();
					return;
				}
				for (int i = 0; i < cmd.Length; i++)
				{
					if (cmd[i] == null || !cmd[i].isPointerPressInside())
					{
						continue;
					}
					if (testConnect == -1 || testConnect == 0)
					{
						if (cmd[i].caption.IndexOf(mResources.server) != -1)
						{
							cmd[i].performAction();
						}
					}
					else
					{
						cmd[i].performAction();
					}
				}
			}
			else if (loadScreen)
			{
				if (GameCanvas.keyPressed[8])
				{
					GameCanvas.keyPressed[8] = false;
					selected = (selected + 1) % cmd.Length;
					processInput();
				}
				if (GameCanvas.keyPressed[2])
				{
					GameCanvas.keyPressed[2] = false;
					selected = (selected + cmd.Length - 1) % cmd.Length;
					processInput();
				}
			}
			if (!isWait)
			{
				base.updateKey();
			}
		}

		public static void LoadIP()
		{
			ApplyServerConfig();
			Rms.saveRMSInt("svselect", ipSelect);
			GameCanvas.connect();
		}

		public override void switchToMe()
		{
			int cachedVersion = GetCachedResourceVersion();
			if (!loadScreen && cachedVersion < 0)
			{
				ShowResourceScreen();
				return;
			}
			EffectManager.remove();
			GameScr.cmy = 0;
			GameScr.cmx = 0;
			initCommand();
			isWait = false;
			GameCanvas.loginScr = null;
			if (cachedVersion >= 0)
			{
				loadScreen = true;
				GameCanvas.loadBG(1);
			}
			bigOk = true;
			cmd[2 + nCmdPlay].caption = mResources.server + ": " + nameServer[ipSelect];
			center = new Command(string.Empty, this, cmd[selected].idAction, null);
			cmd[1 + nCmdPlay].caption = mResources.change_account;
			if (cmd.Length == 5 + nCmdPlay)
			{
				cmd[4 + nCmdPlay].caption = "Xóa dữ liệu";
			}
			Char.isLoadingMap = false;
			mSystem.resetCurInapp();
			base.switchToMe();
		}

		public void switchToMe2()
		{
			int cachedVersion = GetCachedResourceVersion();
			if (!loadScreen && cachedVersion < 0)
			{
				ShowResourceScreen();
				return;
			}
			GameScr.cmy = 0;
			GameScr.cmx = 0;
			initCommand();
			isWait = false;
			GameCanvas.loginScr = null;
			if (cachedVersion >= 0)
			{
				loadScreen = true;
				GameCanvas.loadBG(1);
			}
			bigOk = true;
			cmd[2 + nCmdPlay].caption = mResources.server + ": " + nameServer[ipSelect];
			center = new Command(string.Empty, this, cmd[selected].idAction, null);
			cmd[1 + nCmdPlay].caption = mResources.change_account;
			if (cmd.Length == 5 + nCmdPlay)
			{
				cmd[4 + nCmdPlay].caption = "Xóa dữ liệu";
			}
			mSystem.resetCurInapp();
			base.switchToMe();
		}

		public void cancel()
		{
			Controller.isLoadingData = false;
			Session_ME.gI().clearSendingMessage();
			Session_ME2.gI().clearSendingMessage();
			Session_ME.gI().close();
			Session_ME2.gI().close();
			ShowResourceScreen();
		}

		internal void ResourceDownloadFailed()
		{
			cancel();
			GameCanvas.startOKDlg("Tải dữ liệu game bị gián đoạn. Hãy kiểm tra kết nối rồi bấm Tải dữ liệu để thử lại.");
		}

		internal static int GetCachedResourceVersion()
		{
			return int.TryParse(Rms.loadRMSString("ResVersion"), out int version) && version >= 0 ? version : -1;
		}

		internal void RefreshResourceDeadline()
		{
			resourceDeadline = Time.realtimeSinceStartup + ResourceTimeoutSeconds;
		}

		public void perform(int idAction, object p)
		{
			switch (idAction)
			{
			case 1:
				Session_ME.gI().close();
				isAutoConect = false;
				countDieConnect = 0;
				loadScreen = true;
				testConnect = 0;
				isGetData = false;
				Rms.clearAll();
				switchToMe();
				return;
			case 4:
				cancel();
				return;
			case 2:
				if (isGetData)
				{
					return;
				}
				stopDownload = false;
				cmdDownload = new Command(mResources.huy, this, 4, null);
				cmdDownload.x = GameCanvas.w / 2 - mScreen.cmdW / 2;
				cmdDownload.y = Mathf.Min(GameCanvas.hh + 65, GameCanvas.h - mScreen.cmdH);
				right = null;
				if (!GameCanvas.isTouch)
				{
					cmdDownload.x = GameCanvas.w / 2 - mScreen.cmdW / 2;
					cmdDownload.y = GameCanvas.h - mScreen.cmdH - 1;
				}
				center = new Command(string.Empty, this, 4, null);
				cmdDownload.isFocus = !GameCanvas.isTouch;
				isGetData = true;
				RefreshResourceDeadline();
				GameCanvas.connect();
				return;
			case 3:
			{
				if (GameCanvas.loginScr == null)
				{
					GameCanvas.loginScr = new LoginScr();
				}
				GameCanvas.loginScr.switchToMe();
				bool num = Rms.loadRMSString("acc") != null && !Rms.loadRMSString("acc").Equals(string.Empty);
				bool flag = Rms.loadRMSString("userAo" + ipSelect) != null && !Rms.loadRMSString("userAo" + ipSelect).Equals(string.Empty);
				if (!num && !flag)
				{
					GameCanvas.connect();
					string text = Rms.loadRMSString("userAo" + ipSelect);
					if (text == null || text.Equals(string.Empty))
					{
						Service.gI().login2(string.Empty);
					}
					else
					{
						GameCanvas.loginScr.isLogin2 = true;
						GameCanvas.connect();
						Service.gI().setClientType();
						Service.gI().login(text, string.Empty, GameMidlet.VERSION, 1);
					}
					if (Session_ME.connected)
					{
						GameCanvas.startWaitDlg();
					}
					else
					{
						GameCanvas.startOKDlg(mResources.maychutathoacmatsong);
					}
				}
				else
				{
					GameCanvas.loginScr.doLogin();
				}
				LoginScr.serverName = nameServer[ipSelect];
				return;
			}
			case 5:
				doUpdateServer();
				return;
			case 6:
				ipSelect = GameCanvas.menu.menuSelectedItem;
				selectServer();
				return;
			case 7:
				if (GameCanvas.loginScr == null)
				{
					GameCanvas.loginScr = new LoginScr();
				}
				GameCanvas.loginScr.switchToMe();
				return;
			case 9:
				Rms.saveRMSInt("lowGraphic", 1);
				GameCanvas.startOK(mResources.plsRestartGame, 8885, null);
				return;
			case 10:
				Rms.saveRMSInt("lowGraphic", 0);
				GameCanvas.startOK(mResources.plsRestartGame, 8885, null);
				return;
			case 11:
			{
				if (GameCanvas.loginScr == null)
				{
					GameCanvas.loginScr = new LoginScr();
				}
				GameCanvas.loginScr.switchToMe();
				string text2 = Rms.loadRMSString("userAo" + ipSelect);
				if (text2 == null || text2.Equals(string.Empty))
				{
					Service.gI().login2(string.Empty);
				}
				else
				{
					GameCanvas.loginScr.isLogin2 = true;
					GameCanvas.connect();
					Service.gI().setClientType();
					Service.gI().login(text2, string.Empty, GameMidlet.VERSION, 1);
				}
				GameCanvas.startWaitDlg(mResources.PLEASEWAIT);
				return;
			}
			case 12:
				GameMidlet.instance.exit();
				return;
			case 13:
				if (!isGetData || loadScreen)
				{
					switch (mSystem.clientType)
					{
					case 1:
						mSystem.callHotlineJava();
						break;
					case 3:
					case 5:
						mSystem.callHotlineIphone();
						break;
					case 4:
						mSystem.callHotlinePC();
						break;
					case 6:
						mSystem.callHotlineWindowsPhone();
						break;
					case 2:
						break;
					}
					return;
				}
				break;
			case 1000:
				GameCanvas.connect();
				return;
			case 10100:
				if (GameCanvas.loginScr == null)
				{
					GameCanvas.loginScr = new LoginScr();
				}
				GameCanvas.loginScr.switchToMe();
				GameCanvas.connect();
				Service.gI().login2(string.Empty);
				GameCanvas.startWaitDlg();
				LoginScr.serverName = nameServer[ipSelect];
				return;
			}
			switch (idAction)
			{
			case 8:
			{
				Command cmdYes = new Command(mResources.YES, GameCanvas.serverScreen, 15, null);
				Command cmdNo = new Command(mResources.NO, GameCanvas.serverScreen, 16, null);
				GameCanvas.startYesNoDlg(mResources.deletaDataNote, cmdYes, cmdNo);
				break;
			}
			case 15:
				Rms.clearAll();
				GameCanvas.startOK(mResources.plsRestartGame, 8885, null);
				break;
			case 16:
				InfoDlg.hide();
				GameCanvas.currentDialog = null;
				break;
			case 17:
				if (GameCanvas.serverScr == null)
				{
					GameCanvas.serverScr = new ServerScr();
				}
				GameCanvas.serverScr.switchToMe();
				break;
			case 18:
				GameCanvas.endDlg();
				InfoDlg.hide();
				if (GameCanvas.serverScr == null)
				{
					GameCanvas.serverScr = new ServerScr();
				}
				GameCanvas.serverScr.switchToMe();
				break;
			case 19:
				if (mSystem.clientType == 1)
				{
					InfoDlg.hide();
					GameCanvas.currentDialog = null;
				}
				else
				{
					countDieConnect = 0;
					testConnect = 0;
					isAutoConect = true;
				}
				break;
			}
		}

		public void init()
		{
			if (!loadScreen)
			{
				cmdDownload = new Command(mResources.taidulieu, this, 2, null);
				cmdDownload.isFocus = true;
				cmdDownload.x = GameCanvas.w / 2 - mScreen.cmdW / 2;
				cmdDownload.y = GameCanvas.hh + 45;
				if (cmdDownload.y > GameCanvas.h - 26)
				{
					cmdDownload.y = GameCanvas.h - 26;
				}
				center = new Command(string.Empty, this, 2, null);
			}
			if (!GameCanvas.isTouch)
			{
				selected = 0;
				processInput();
			}
		}

		public void show2()
		{
			if (GameCanvas.currentScreen == this && isGetData)
			{
				return;
			}
			ShowResourceScreen();
			perform(2, null);
		}

		private void ShowResourceScreen()
		{
			GameCanvas.endDlg();
			GameScr.cmx = 0;
			GameScr.cmy = 0;
			initCommand();
			loadScreen = false;
			percent = 0;
			bigOk = false;
			isGetData = false;
			stopDownload = true;
			resourceRequestSent = false;
			resourceDeadline = 0f;
			flagServer = 0;
			p = 0;
			demPercent = 0;
			nBig = -1;
			strWait = mResources.PLEASEWAIT;
			GameCanvas.isLoading = false;
			Char.isLoadingMap = false;
			init();
			base.switchToMe();
		}
	}
}
