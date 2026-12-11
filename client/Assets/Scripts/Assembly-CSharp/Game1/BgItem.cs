using System.Collections.Generic;

namespace Game1
{
	public class BgItem
	{
		public int id;

		public int trans;

		public short idImage;

		public int x;

		public int y;

		public int dx;

		public int dy;

		public sbyte layer;

		public int[] tileX;

		public int[] tileY;

		public static MyHashTable imgNew = new MyHashTable();

		public static MyVector vKeysNew = new MyVector();

		public static MyVector vKeysLast = new MyVector();

		public int transX;

		public int transY;

		public static int[] idNotBlend = new int[61]
		{
			79, 80, 81, 82, 83, 84, 85, 86, 87, 88,
			89, 90, 91, 92, 95, 144, 99, 100, 101, 102,
			103, 104, 105, 106, 107, 108, 109, 110, 111, 112,
			113, 114, 115, 117, 118, 119, 120, 121, 122, 123,
			124, 125, 126, 127, 132, 133, 134, 139, 140, 141,
			142, 143, 144, 145, 146, 147, 171, 121, 122, 229,
			218
		};

		public static int[] isMiniBgz = new int[18]
		{
			79, 80, 81, 85, 86, 90, 91, 92, 99, 100,
			101, 102, 103, 104, 105, 106, 107, 108
		};

		public static sbyte[] newSmallVersion;

		private static readonly HashSet<int> unblendedImages = new HashSet<int>(idNotBlend);

		private static readonly HashSet<int> miniBackgroundImages = new HashSet<int>(isMiniBgz);

		private short keyedImageId;
		private sbyte keyedLayer;
		private string imageKey;
		private string blendedKey;

		public static void clearHashTable()
		{
		}

		internal static void removeCachedImages(string key)
		{
			removeCachedImage(key);
			removeCachedImage(key + "blend1");
			removeCachedImage(key + "blend3");
		}

		private static void removeCachedImage(string key)
		{
			Image image = (Image)imgNew.get(key);
			imgNew.remove(key);
			image?.releaseOwnedTexture();
		}

		public static bool isExistKeyNews(string keyNew)
		{
			for (int i = 0; i < vKeysNew.size(); i++)
			{
				if (((string)vKeysNew.elementAt(i)).Equals(keyNew))
				{
					return true;
				}
			}
			return false;
		}

		public bool isNotBlend()
		{
			return mGraphics.zoomLevel == 1 || TileMap.isInAirMap() || unblendedImages.Contains(idImage);
		}

		public bool isMiniBg() => miniBackgroundImages.Contains(idImage);

		private void updateImageKeys()
		{
			if (imageKey == null || keyedImageId != idImage || keyedLayer != layer)
			{
				keyedImageId = idImage;
				keyedLayer = layer;
				imageKey = idImage.ToString();
				blendedKey = imageKey + "blend" + layer;
			}
		}

		public void changeColor()
		{
			updateImageKeys();
			changeColor((Image)imgNew.get(imageKey));
		}

		internal void changeColor(Image image)
		{
			updateImageKeys();
			if (image == null || image.getRealImageWidth() <= 4 || layer == 2 || layer == 4 || isNotBlend()
				|| imgNew.get(blendedKey) is Image)
			{
				return;
			}
			sbyte[] bytes = Rms.loadRMS("x" + mGraphics.zoomLevel + "blend" + idImage + "layer" + layer);
			Image blended = bytes == null ? null : Image.createImage(bytes, 0, bytes.Length);
			imgNew.put(blendedKey, blended ?? BgItemMn.blendImage(image, layer, idImage));
		}

		public void paint(mGraphics g)
		{
			if (ModFunc.GiamDungLuong || Char.isLoadingMap || idImage == 96 || (idImage == 279 && GameScr.gI().tMabuEff >= 110))
			{
				return;
			}
			int cmx = GameScr.cmx;
			int cmy = GameScr.cmy;
			updateImageKeys();
			string key = layer == 2 || layer == 4 || isNotBlend() ? imageKey : blendedKey;
			Image image = (Image)imgNew.get(key) ?? (Image)imgNew.get(imageKey);
			if (image?.texture == null)
			{
				return;
			}
			if (layer == 4)
			{
				transX = -cmx / 2 + 100;
			}
			if (idImage == 28 && layer == 3)
			{
				transX = -cmx / 3 + 200;
			}
			if ((idImage == 67 || idImage == 68 || idImage == 69 || idImage == 70) && layer == 3)
			{
				transX = -cmx / 3 + 200;
			}
			if (layer < 4 && isMiniBg())
			{
				transX = -(cmx >> 4) + 50;
				transY = (cmy >> 5) - 15;
			}
			int num = x + dx + transX;
			int num2 = y + dy + transY;
			int width = image.getWidth();
			int height = image.getHeight();
			if (num2 + height < cmy || num2 > cmy + GameCanvas.h)
			{
				return;
			}
			if (num + width >= cmx && num <= cmx + GameCanvas.w)
			{
				g.drawRegion(image, 0, 0, width, height, trans, num, num2, 0);
				if (idImage == 11 && TileMap.mapID != 122)
				{
					g.setClip(num, num2 + 24, 48, 14);
					for (int i = 0; i < 2; i++)
					{
						g.drawRegion(TileMap.imgWaterflow, 0, (GameCanvas.gameTick % 8 >> 2) * 24, 24, 24, 0, num + i * 24, num2 + 24, 0);
					}
					g.setClip(GameScr.cmx, GameScr.cmy, GameScr.gW, GameScr.gH);
				}
			}
			int mirroredX = TileMap.pxw - num;
			if (idImage > 137 && mirroredX >= cmx && mirroredX - width <= cmx + GameCanvas.w
				&& TileMap.isDoubleMap() && idImage != 156 && idImage != 159 && idImage != 157 && idImage != 165
				&& idImage != 167 && idImage != 168 && idImage != 169 && idImage != 170 && idImage != 238 && (idImage < 241 || idImage >= 266))
			{
				g.drawRegion(image, 0, 0, width, height, 2, mirroredX, num2, StaticObj.TOP_RIGHT);
			}
		}
	}
}
