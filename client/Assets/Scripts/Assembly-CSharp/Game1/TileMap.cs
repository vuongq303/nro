using System;

namespace Game1
{
	public class TileMap
	{
		public static int tmw;

		public static int tmh;

		public static int pxw;

		public static int pxh;

		public static int tileID;

		public static int lastTileID = -1;

		public static int[] maps;

		public static int[] types;

		public static Image[] imgTile;

		public static Image imgWaterfall;

		public static Image imgTopWaterfall;

		public static Image imgWaterflow;

		public static Image imgWaterlowN;

		public static Image imgWaterlowN2;

		public static sbyte size = 24;

		private static int bx;

		private static int dbx;

		private static int fx;

		private static int dfx;

		public static bool isMapDouble = false;

		public static string mapName = string.Empty;

		public static sbyte versionMap = 1;

		public static int mapID;

		public static int lastBgID = -1;

		public static int zoneID;

		public static int bgID;

		public static int bgType;

		public static int lastType = -1;

		public static int typeMap;

		public static sbyte planetID;

		public static sbyte lastPlanetId = -1;

		public static MyVector vGo = new MyVector();

		public static MyVector vItemBg = new MyVector();

		public static MyVector vCurrItem = new MyVector();

		public static string[] mapNames;

		public static sbyte MAP_NORMAL = 0;

		public static Image bong;

		public static Image[] bgItem = new Image[8];

		public static MyVector vObject = new MyVector();

		public static int[] offlineId = new int[6] { 21, 22, 23, 39, 40, 41 };

		public static int[] highterId = new int[6] { 21, 22, 23, 24, 25, 26 };

		public static int[] toOfflineId = new int[3] { 0, 7, 14 };

		private static int[][] tileFlagsBySprite;

		public static Image imgLight = GameCanvas.loadImage("/bg/light.png");

		public static int sizeMiniMap = 2;

		public static int gssx;

		public static int gssxe;

		public static int gssy;

		public static int gssye;

		public static int countx;

		public static int county;

		private static int[] colorMini = new int[2] { 5257738, 8807192 };

		public static int yWater = 0;

		public static void loadBg()
		{
			bong = GameCanvas.loadImage("/mainImage/myTexture2dbong.png");
			if (mGraphics.zoomLevel != 1 && !Main.isIpod && !Main.isIphone4)
			{
				imgLight = GameCanvas.loadImage("/bg/light.png");
			}
		}

		public static bool isVoDaiMap()
		{
			if (mapID != 51 && mapID != 103 && mapID != 112 && mapID != 113 && mapID != 129)
			{
				return mapID == 130;
			}
			return true;
		}

		public static bool isTrainingMap()
		{
			if (mapID != 39 && mapID != 40)
			{
				return mapID == 41;
			}
			return true;
		}

		public static bool mapPhuBang()
		{
			if (GameScr.phuban_Info != null)
			{
				return mapID == GameScr.phuban_Info.idmapPaint;
			}
			return false;
		}

		public static BgItem getBIById(int id)
		{
			for (int i = 0; i < vItemBg.size(); i++)
			{
				BgItem bgItem = (BgItem)vItemBg.elementAt(i);
				if (bgItem.id == id)
				{
					return bgItem;
				}
			}
			return null;
		}

		public static bool isOfflineMap()
		{
			for (int i = 0; i < offlineId.Length; i++)
			{
				if (mapID == offlineId[i])
				{
					return true;
				}
			}
			return false;
		}

		public static bool isExistMoreOne(int id)
		{
			if (id == 156 || id == 330 || id == 345 || id == 334)
			{
				return false;
			}
			if (mapID == 54 || mapID == 55 || mapID == 56 || mapID == 57 || mapID == 58 || mapID == 59 || mapID == 103)
			{
				return false;
			}
			int num = 0;
			for (int i = 0; i < vCurrItem.size(); i++)
			{
				if (((BgItem)vCurrItem.elementAt(i)).id == id)
				{
					num++;
				}
			}
			return num > 2;
		}

		public static void loadTileImage()
		{
			if (imgWaterfall == null)
			{
				imgWaterfall = GameCanvas.loadImageRMS("/tWater/wtf.png");
			}
			if (imgTopWaterfall == null)
			{
				imgTopWaterfall = GameCanvas.loadImageRMS("/tWater/twtf.png");
			}
			if (imgWaterflow == null)
			{
				imgWaterflow = GameCanvas.loadImageRMS("/tWater/wts.png");
			}
			if (imgWaterlowN == null)
			{
				imgWaterlowN = GameCanvas.loadImageRMS("/tWater/wtsN.png");
			}
			if (imgWaterlowN2 == null)
			{
				imgWaterlowN2 = GameCanvas.loadImageRMS("/tWater/wtsN2.png");
			}
		}

		internal static void loadTileSetInfo(myReader reader)
		{
			int setCount = reader.readUnsignedByte();
			if (setCount == 0)
			{
				throw new InvalidOperationException("Empty tileset definitions");
			}
			int[][] sets = new int[setCount][];
			for (int i = 0; i < sets.Length; i++)
			{
				int[] spriteFlags = new int[256];
				int ruleCount = reader.readUnsignedByte();
				for (int j = 0; j < ruleCount; j++)
				{
					int flags = reader.readInt();
					int spriteCount = reader.readUnsignedByte();
					for (int k = 0; k < spriteCount; k++)
					{
						spriteFlags[reader.readUnsignedByte()] |= flags;
					}
				}
				sets[i] = spriteFlags;
			}
			tileFlagsBySprite = sets;
		}

		public static void loadMap(int tileId)
		{
			if (tileFlagsBySprite == null || tileId < 1 || tileId > tileFlagsBySprite.Length)
			{
				throw new InvalidOperationException("Missing tileset " + tileId);
			}
			if (maps == null || types == null || maps.Length != tmw * tmh || types.Length != maps.Length)
			{
				throw new InvalidOperationException("Invalid map tile arrays");
			}
			pxh = tmh * size;
			pxw = tmw * size;
			int[] spriteFlags = tileFlagsBySprite[tileId - 1];
			for (int i = 0; i < maps.Length; i++)
			{
				types[i] = spriteFlags[maps[i]];
			}
		}

		public static bool isInAirMap()
		{
			if (mapID != 45 && mapID != 46)
			{
				return mapID == 48;
			}
			return true;
		}

		public static bool isDoubleMap()
		{
			if (!isMapDouble && mapID != 45 && mapID != 46 && mapID != 48 && mapID != 51 && mapID != 52 && mapID != 103 && mapID != 112 && mapID != 113 && mapID != 115 && mapID != 117 && mapID != 118 && mapID != 119 && mapID != 120 && mapID != 121 && mapID != 125 && mapID != 129)
			{
				return mapID == 130;
			}
			return true;
		}

		public static void getTile()
		{
			Image[] previous = imgTile;
			imgTile = loadTileImages();
			if (previous != null)
			{
				foreach (Image image in previous)
				{
					image?.releaseOwnedTexture();
				}
			}
		}

		private static Image[] loadTileImages()
		{
			if (Main.typeClient == 3 || Main.typeClient == 5)
			{
				if (mGraphics.zoomLevel == 1)
				{
					return new[] { GameCanvas.loadImage("/t/" + tileID + ".png") };
				}
				Image[] images = new Image[100];
				for (int i = 0; i < images.Length; i++)
				{
					images[i] = GameCanvas.loadImage("/t/" + tileID + "/" + (i + 1) + ".png");
				}
				return images;
			}
			if (mGraphics.zoomLevel == 1)
			{
				Image[] images = new Image[100];
				for (int i = 0; i < images.Length; i++)
				{
					string path = "/t/" + tileID + "/t_" + (i < 9 ? "0" : string.Empty) + (i + 1);
					images[i] = GameCanvas.loadImage(path);
				}
				return images;
			}
			string tilePath = "/t/" + tileID;
			Image firstTile = GameCanvas.loadImageRMS(tilePath + "$1.png");
			if (firstTile != null)
			{
				Rms.DeleteStorage("x" + mGraphics.zoomLevel + "t" + tileID);
				Image[] images = new Image[100];
				images[0] = firstTile;
				for (int i = 1; i < images.Length; i++)
				{
					images[i] = GameCanvas.loadImageRMS(tilePath + "$" + (i + 1) + ".png");
				}
				return images;
			}
			Image atlas = GameCanvas.loadImageRMS(tilePath + ".png");
			if (atlas == null)
			{
				return null;
			}
			Rms.DeleteStorage("$");
			return new[] { atlas };
		}

		public static void paintTile(mGraphics g, int frame, int indexX, int indexY)
		{
			paintTile(g, frame, indexX * size, indexY * size, size, size);
		}

		public static void paintTile(mGraphics g, int frame, int x, int y, int w, int h)
		{
			if (imgTile == null || frame < 0)
			{
				return;
			}
			if (imgTile.Length == 1)
			{
				Image atlas = imgTile[0];
				if (atlas != null && w <= atlas.getWidth() && (frame + 1) * w <= atlas.getHeight())
				{
					g.drawRegion(atlas, 0, frame * w, w, w, 0, x, y, 0);
				}
			}
			else if (frame < imgTile.Length)
			{
				g.drawImage(imgTile[frame], x, y, 0);
			}
		}

		public static void paintTilemap(mGraphics g)
		{
			if (ModFunc.GiamDungLuong || Char.isLoadingMap || maps == null || types == null)
			{
				return;
			}
			GameScr.gI().paintBgItem(g, 1);
			for (int i = 0; i < GameScr.vItemMap.size(); i++)
			{
				((ItemMap)GameScr.vItemMap.elementAt(i)).paintAuraItemEff(g);
			}
			int startY = System.Math.Max(0, GameScr.gssy);
			int endY = System.Math.Min(tmh, GameScr.gssye);
			int startX = System.Math.Max(1, GameScr.gssx);
			int endX = System.Math.Min(tmw - 1, GameScr.gssxe);
			int waterfallFrame = 24 * (GameCanvas.gameTick % 8 >> 1);
			for (int j = startX; j < endX; j++)
			{
				int index = startY * tmw + j;
				for (int k = startY; k < endY; k++, index += tmw)
				{
					int num = maps[index] - 1;
					int flags = types[index];
					if ((flags & 0x100) == 256)
					{
						continue;
					}
					if ((flags & 0x20) == 32)
					{
						g.drawRegion(imgWaterfall, 0, waterfallFrame, 24, 24, 0, j * size, k * size, 0);
					}
					else if ((flags & 0x80) == 128)
					{
						g.drawRegion(imgTopWaterfall, 0, waterfallFrame, 24, 24, 0, j * size, k * size, 0);
					}
					else
					{
						if (tileID == 13 && num != -1)
						{
							continue;
						}
						if (tileID == 2 && (flags & 0x210) == 0x210 && num != -1)
						{
							paintTile(g, num, j * size, k * size, 24, 1);
							paintTile(g, num, j * size, k * size + 1, 24, 24);
						}
						if ((flags & 0x10) == 16)
						{
							bx = j * size - GameScr.cmx;
							dbx = bx - GameScr.gW2;
							dfx = (size - 2) * dbx / size;
							fx = dfx + GameScr.gW2;
							paintTile(g, num, fx + GameScr.cmx, k * size, 24, 24);
						}
						else if ((flags & 0x200) == 512)
						{
							if (num != -1)
							{
								paintTile(g, num, j * size, k * size, 24, 1);
								paintTile(g, num, j * size, k * size + 1, 24, 24);
							}
						}
						else if (num != -1)
						{
							paintTile(g, num, j, k);
						}
					}
				}
			}
			if (tmw > 1 && GameScr.cmx < 24)
			{
				for (int l = startY; l < endY; l++)
				{
					int num2 = maps[l * tmw + 1] - 1;
					if (num2 != -1)
					{
						paintTile(g, num2, 0, l);
					}
				}
			}
			if (tmw < 2 || GameScr.cmx <= GameScr.cmxLim)
			{
				return;
			}
			int num3 = tmw - 2;
			for (int m = startY; m < endY; m++)
			{
				int num4 = maps[m * tmw + num3] - 1;
				if (num4 != -1)
				{
					paintTile(g, num4, num3 + 1, m);
				}
			}
		}

		public static bool isWaterEff()
		{
			if (mapID != 54 && mapID != 55 && mapID != 56 && mapID != 57 && mapID != 138)
			{
				return mapID != 167;
			}
			return false;
		}

		public static void paintOutTilemap(mGraphics g)
		{
			if (GameCanvas.lowGraphic || Char.isLoadingMap || types == null)
			{
				return;
			}
			bool hasWaterEffect = isWaterEff();
			Image waterImage = tileID == 5 ? imgWaterlowN : tileID == 8 ? imgWaterlowN2 : imgWaterflow;
			int waterFrame = (GameCanvas.gameTick % 8 >> 2) * 24;
			int startY = System.Math.Max(0, GameScr.gssy);
			int endY = System.Math.Min(tmh, GameScr.gssye);
			int endX = System.Math.Min(tmw, GameScr.gssxe);
			for (int i = System.Math.Max(0, GameScr.gssx); i < endX; i++)
			{
				int index = startY * tmw + i;
				for (int j = startY; j < endY; j++, index += tmw)
				{
					if ((types[index] & 0x40) != 64)
					{
						continue;
					}
					if (!hasWaterEffect)
					{
						g.drawRegion(waterImage, 0, 0, 24, 24, 0, i * size, j * size - 1, 0);
						g.drawRegion(waterImage, 0, 0, 24, 24, 0, i * size, j * size - 3, 0);
					}
					g.drawRegion(waterImage, 0, waterFrame, 24, 24, 0, i * size, j * size - 12, 0);
					if (yWater == 0 && hasWaterEffect)
					{
						yWater = j * size - 12;
						int color = 16777215;
						if (GameCanvas.typeBg == 2)
						{
							color = 10871287;
						}
						else if (GameCanvas.typeBg == 4)
						{
							color = 8111470;
						}
						else if (GameCanvas.typeBg == 7)
						{
							color = 5693125;
						}
						else if (GameCanvas.typeBg == 19)
						{
							color = 16711680;
						}
						BackgroudEffect.addWater(color, yWater + 15);
					}
				}
			}
			BackgroudEffect.paintWaterAll(g);
		}

		public static void loadMapFromResource(int mapID)
		{
			DataInputStream stream = MyStream.readFile("/mymap/" + mapID);
			if (stream == null)
			{
				throw new InvalidOperationException("Map resource is missing: " + mapID);
			}
			loadMapTemplate(stream.r);
		}

		internal static void loadMapTemplate(myReader reader)
		{
			int width = reader.readUnsignedByte();
			int height = reader.readUnsignedByte();
			int count = width * height;
			if (count == 0 || reader.available() < count)
			{
				throw new InvalidOperationException("Invalid map template dimensions or incomplete tile data");
			}

			int[] mapTiles = new int[count];
			for (int i = 0; i < count; i++)
			{
				mapTiles[i] = reader.readUnsignedByte();
			}
			int[] mapTypes = new int[count];
			tmw = width;
			tmh = height;
			maps = mapTiles;
			types = mapTypes;
		}

		private static int getTileIndex(int x, int y)
		{
			if (types == null || x < 0 || x >= tmw || y < 0 || y >= tmh)
			{
				return -1;
			}
			int index = y * tmw + x;
			return index < types.Length ? index : -1;
		}

		private static int pixelTileIndex(int px, int py)
		{
			if (px < 0 || py < 0)
			{
				return -1;
			}
			return getTileIndex(px / size, py / size);
		}

		public static int tileTypeAt(int x, int y)
		{
			int index = getTileIndex(x, y);
			return index >= 0 ? types[index] : 1000;
		}

		public static int tileTypeAtPixel(int px, int py)
		{
			int index = pixelTileIndex(px, py);
			return index >= 0 ? types[index] : 1000;
		}

		public static bool tileTypeAt(int px, int py, int t)
		{
			int index = pixelTileIndex(px, py);
			return index >= 0 && (types[index] & t) == t;
		}

		public static void setTileTypeAtPixel(int px, int py, int t)
		{
			int index = pixelTileIndex(px, py);
			if (index >= 0)
			{
				types[index] |= t;
			}
		}

		public static void killTileTypeAt(int px, int py, int t)
		{
			int index = pixelTileIndex(px, py);
			if (index >= 0)
			{
				types[index] &= ~t;
			}
		}

		public static int tileYofPixel(int py)
		{
			return py / size * size;
		}

		public static int tileXofPixel(int px)
		{
			return px / size * size;
		}

		public static void loadMainTile()
		{
			if (lastTileID != tileID)
			{
				getTile();
				lastTileID = tileID;
			}
		}
	}
}
