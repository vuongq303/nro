using System;
using UnityEngine;

namespace Game1
{
	public class Image
	{
		internal const int MaxEncodedBytes = 16 * 1024 * 1024;
		private const long MaxRuntimePixels = 16 * 1024 * 1024;
		private bool ownsTexture;

		public Texture2D texture;

		public static Image imgTemp;

		public static string filenametemp;

		public static byte[] datatemp;

		public static Image imgSrcTemp;

		public static int xtemp;

		public static int ytemp;

		public static int wtemp;

		public static int htemp;

		public static int transformtemp;

		public int w;

		public int h;

		public static int status;

		public Color colorBlend = Color.black;

		public Image() : this(new Texture2D(1, 1, TextureFormat.RGBA32, mipChain: false), true)
		{
		}

		private Image(Texture2D texture, bool ownsTexture)
		{
			this.texture = texture;
			this.ownsTexture = ownsTexture;
		}

		public static Image createImage(string filename)
		{
			return __createImage(filename);
		}

		public static Image createImage(byte[] imageData)
		{
			return __createImage(imageData);
		}

		public static Image createImage(int w, int h)
		{
			return __createImage(w, h);
		}

		public static Image createImage(sbyte[] imageData, int offset, int lenght)
		{
			return createFromSignedBytes(imageData, offset, lenght, readable: true);
		}

		internal static Image createIcon(sbyte[] imageData)
		{
			return createFromSignedBytes(imageData, 0, imageData == null ? 0 : imageData.Length, readable: false);
		}

		private static Image createFromSignedBytes(sbyte[] imageData, int offset, int length, bool readable)
		{
			if (imageData == null || offset < 0 || length <= 0 || length > MaxEncodedBytes
				|| offset > imageData.Length - length)
			{
				return null;
			}
			byte[] array = new byte[length];
			Buffer.BlockCopy(imageData, offset, array, 0, length);
			return __createImage(array, readable);
		}

		public static byte convertSbyteToByte(sbyte var)
		{
			if (var > 0)
			{
				return (byte)var;
			}
			return (byte)(var + 256);
		}

		public static Image createRGBImage(int[] rbg, int w, int h, bool bl)
		{
			Image image = createImage(w, h);
			if (image == null)
			{
				return null;
			}
			if (rbg == null || rbg.Length != (long)w * h)
			{
				image.releaseOwnedTexture();
				return null;
			}
			Color[] array = new Color[rbg.Length];
			for (int i = 0; i < array.Length; i++)
			{
				array[i] = setColorFromRBG(rbg[i]);
			}
			image.texture.SetPixels(0, 0, w, h, array);
			image.texture.Apply();
			return image;
		}

		public static Color setColorFromRBG(int rgb)
		{
			int num = rgb & 0xFF;
			int num2 = (rgb >> 8) & 0xFF;
			float num3 = (rgb >> 16) & 0xFF;
			return new Color(b: (float)num / 256f, g: (float)num2 / 256f, r: num3 / 256f);
		}

		public static void update()
		{
			if (status == 2)
			{
				status = 1;
				imgTemp = __createEmptyImage();
				status = 0;
			}
			else if (status == 3)
			{
				status = 1;
				imgTemp = __createImage(filenametemp);
				status = 0;
			}
			else if (status == 4)
			{
				status = 1;
				imgTemp = __createImage(datatemp);
				status = 0;
			}
			else if (status == 5)
			{
				status = 1;
				imgTemp = __createImage(imgSrcTemp, xtemp, ytemp, wtemp, htemp, transformtemp);
				status = 0;
			}
			else if (status == 6)
			{
				status = 1;
				imgTemp = __createImage(wtemp, htemp);
				status = 0;
			}
		}

		private static Image __createImage(string filename)
		{
			Texture2D texture2D = Resources.Load<Texture2D>(filename);
			if (texture2D == null)
			{
				throw new Exception("NULL POINTER EXCEPTION AT Image __createImage " + filename);
			}
			Image image = new Image(texture2D, false);
			image.w = image.texture.width;
			image.h = image.texture.height;
			setTextureQuality(image);
			return image;
		}

		private static Image __createImage(byte[] imageData, bool readable = true)
		{
			if (imageData == null || imageData.Length == 0 || imageData.Length > MaxEncodedBytes
				|| !validPngDimensions(imageData))
			{
				return null;
			}
			Image image = new Image();
			try
			{
				if (!image.texture.LoadImage(imageData, markNonReadable: !readable)
					|| !validDimensions(image.texture.width, image.texture.height))
				{
					image.releaseOwnedTexture();
					return null;
				}
				image.w = image.texture.width;
				image.h = image.texture.height;
				setTextureQuality(image);
			}
			catch (Exception)
			{
				image.releaseOwnedTexture();
				return null;
			}
			return image;
		}

		private static Image __createImage(Image src, int x, int y, int w, int h, int transform)
		{
			if (src == null || src.texture == null || !src.texture.isReadable || !validDimensions(w, h)
				|| x < 0 || y < 0 || x > src.texture.width - w || y > src.texture.height - h)
			{
				return null;
			}
			Image image = new Image(new Texture2D(w, h, TextureFormat.RGBA32, mipChain: false), true);
			y = src.texture.height - y - h;
			for (int i = 0; i < w; i++)
			{
				for (int j = 0; j < h; j++)
				{
					int num = i;
					if (transform == 2)
					{
						num = w - 1 - i;
					}
					int num2 = j;
					image.texture.SetPixel(i, j, src.texture.GetPixel(x + num, y + num2));
				}
			}
			image.texture.Apply();
			image.w = image.texture.width;
			image.h = image.texture.height;
			setTextureQuality(image);
			return image;
		}

		private static Image __createEmptyImage()
		{
			return new Image();
		}

		public static Image __createImage(int w, int h)
		{
			if (!validDimensions(w, h))
			{
				return null;
			}
			Image obj = new Image(new Texture2D(w, h, TextureFormat.RGBA32, mipChain: false), true);
			setTextureQuality(obj);
			obj.w = w;
			obj.h = h;
			obj.texture.Apply();
			return obj;
		}

		internal void replaceOwnedTexture(Texture2D replacement)
		{
			if (texture != replacement)
			{
				releaseOwnedTexture();
				texture = replacement;
			}
			ownsTexture = texture != null;
			w = texture == null ? 0 : texture.width;
			h = texture == null ? 0 : texture.height;
			if (texture != null)
			{
				setTextureQuality(texture);
			}
		}

		internal void releaseOwnedTexture()
		{
			if (!ownsTexture)
			{
				return;
			}
			if (texture != null)
			{
				UnityEngine.Object.Destroy(texture);
			}
			texture = null;
			w = h = 0;
			ownsTexture = false;
		}

		internal bool hasOwnedTexture()
		{
			return ownsTexture && texture != null;
		}

		private static bool validDimensions(long width, long height)
		{
			int limit = SystemInfo.maxTextureSize;
			return width > 0 && height > 0 && width <= limit && height <= limit && width * height <= MaxRuntimePixels;
		}

		private static bool validPngDimensions(byte[] data)
		{
			if (data.Length < 8 || data[0] != 137 || data[1] != 80 || data[2] != 78 || data[3] != 71
				|| data[4] != 13 || data[5] != 10 || data[6] != 26 || data[7] != 10)
			{
				return true;
			}
			return data.Length >= 24 && validDimensions(readUInt32(data, 16), readUInt32(data, 20));
		}

		private static uint readUInt32(byte[] data, int offset)
		{
			return (uint)data[offset] << 24 | (uint)data[offset + 1] << 16
				| (uint)data[offset + 2] << 8 | data[offset + 3];
		}

		public int getWidth()
		{
			return w / mGraphics.zoomLevel;
		}

		public int getHeight()
		{
			return h / mGraphics.zoomLevel;
		}

		private static void setTextureQuality(Image img)
		{
			setTextureQuality(img.texture);
		}

		public static void setTextureQuality(Texture2D texture)
		{
			texture.anisoLevel = 0;
			texture.filterMode = FilterMode.Point;
			texture.mipMapBias = 0f;
			texture.wrapMode = TextureWrapMode.Clamp;
		}

		public int getRealImageWidth()
		{
			return w;
		}

		public int getRealImageHeight()
		{
			return h;
		}

		public void getRGB(ref int[] data, int x1, int x2, int x, int y, int w, int h)
		{
			Color[] pixels = texture.GetPixels(x, this.h - 1 - y, w, h);
			for (int i = 0; i < pixels.Length; i++)
			{
				data[i] = mGraphics.getIntByColor(pixels[i]);
			}
		}
	}
}
