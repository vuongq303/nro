using UnityEngine;

namespace Game1
{
	public class SplashScr : mScreen
	{
		public static int splashScrStat;

		private bool isCheckConnect;

		private float connectionDeadline;

		public static int nData = -1;

		public static int maxData = -1;

		public static SplashScr instance;

		public SplashScr()
		{
			instance = this;
		}

		public static void loadSplashScr()
		{
			splashScrStat = 0;
		}

		public override void update()
		{
			ServerListScreen.updateDeleteData();
			if (splashScrStat >= 30 && !isCheckConnect)
			{
				isCheckConnect = true;
				if (Rms.loadRMSInt("serverchat") != -1)
				{
					GameScr.isPaintChatVip = Rms.loadRMSInt("serverchat") == 0;
				}
				if (Rms.loadRMSInt("isPlaySound") != -1)
				{
					GameCanvas.isPlaySound = Rms.loadRMSInt("isPlaySound") == 1;
				}
				if (GameCanvas.isPlaySound)
				{
					SoundMn.gI().loadSound(TileMap.mapID);
				}
				SoundMn.gI().getStrOption();
				if (Rms.loadRMSInt("svselect") == -1)
				{
					ServerListScreen.ApplyServerConfig();
					GameCanvas.serverScr.switchToMe();
				}
				else
				{
					ConnectToServer();
				}
			}
			splashScrStat++;
			if (connectionDeadline > 0f && Time.realtimeSinceStartup >= connectionDeadline)
			{
				connectionDeadline = 0f;
				if (Session_ME.gI().isConnected())
				{
					GameCanvas.serverScreen.switchToMe();
				}
				else
				{
					ShowConnectionFailure();
				}
			}
		}

		private void ConnectToServer()
		{
			GameCanvas.endDlg();
			connectionDeadline = Time.realtimeSinceStartup + 15f;
			ServerListScreen.LoadIP();
		}

		internal void ShowConnectionFailure()
		{
			connectionDeadline = 0f;
			Session_ME.gI().clearSendingMessage();
			Session_ME.gI().close();
			string message = $"Không kết nối được máy chủ {GameMidlet.IP}:{GameMidlet.PORT}.";
			GameCanvas.msgdlg.setInfo(message, null, new Command("Thử lại", ConnectToServer), null);
			GameCanvas.msgdlg.show();
		}

		public override void paint(mGraphics g)
		{
			if (ModFunc.imgLogoBig != null && splashScrStat < 30)
			{
				g.setColor(0);
				g.fillRect(0, 0, GameCanvas.w, GameCanvas.h);
				ModFunc.PaintLogoGif(g, GameCanvas.w / 2, GameCanvas.h / 2, 3);
			}
			if (nData >= 0 && maxData > 0)
			{
				g.setColor(0);
				g.fillRect(0, 0, GameCanvas.w, GameCanvas.h);
				ModFunc.PaintLogoGif(g, GameCanvas.w / 2, GameCanvas.h / 2 - 24, StaticObj.BOTTOM_HCENTER);
				if (ServerListScreen.cmdDeleteRMS != null)
				{
					mFont.tahoma_7_white.drawStringBorder(g, mResources.xoadulieu, GameCanvas.w - 2, GameCanvas.h - 15, 1, mFont.tahoma_7_grey);
				}
				GameCanvas.paintShukiren(GameCanvas.hw, GameCanvas.h / 2 + 24, g);
				mFont.tahoma_7b_white.drawString(g, mResources.downloading_data + nData * 100 / maxData + "%", GameCanvas.w / 2, GameCanvas.h / 2, 2);
			}
			else if (splashScrStat >= 30)
			{
				g.setColor(0);
				g.fillRect(0, 0, GameCanvas.w, GameCanvas.h);
				GameCanvas.paintShukiren(GameCanvas.hw, GameCanvas.hh, g);
				if (connectionDeadline > 0f)
				{
					mFont.tahoma_7b_white.drawString(g, mResources.CONNECTING, GameCanvas.hw, GameCanvas.hh + 20, 2);
				}
				if (ServerListScreen.cmdDeleteRMS != null)
				{
					mFont.tahoma_7_white.drawStringBorder(g, mResources.xoadulieu, GameCanvas.w - 2, GameCanvas.h - 15, 1, mFont.tahoma_7_grey);
				}
			}
		}

		public static void LoadImg()
		{
			ModFunc.LoadLogoImages();
			ModFunc.LoadTickImages();
			ModFunc.LoadImgMenuChat();
			ModFunc.LoadLogoGifMenu();
		}
	}
}
