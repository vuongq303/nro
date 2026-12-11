using System;
using System.Collections;
using UnityEngine;

namespace Game1
{
	public class ImgByName
	{
		private const int RequestRetryMilliseconds = 5000;

		public static MyHashTable hashImagePath = new MyHashTable();

		public static void SetImage(string name, Image img, sbyte nFrame)
		{
			if (img != null)
			{
				hashImagePath.put(name, new MainImage(img, nFrame > 0 ? nFrame : (sbyte)1));
			}
		}

		public static MainImage getImagePath(string nameImg, MyHashTable hash)
		{
			nameImg ??= string.Empty;
			MainImage mainImage = (MainImage)hash.get(nameImg);
			if (mainImage == null)
			{
				mainImage = new MainImage();
				MainImage fromRms = getFromRms(nameImg);
				if (fromRms != null)
				{
					mainImage.img = fromRms.img;
					mainImage.nFrame = fromRms.nFrame;
				}
				hash.put(nameImg, mainImage);
			}
			mainImage.count = GameCanvas.timeNow / 1000;
			if (mainImage.img == null)
			{
				int now = Environment.TickCount;
				if (!mainImage.lastRequestTick.HasValue || unchecked(now - mainImage.lastRequestTick.Value) >= RequestRetryMilliseconds)
				{
					mainImage.lastRequestTick = now;
					Service.gI().getImgByName(nameImg);
				}
			}
			return mainImage;
		}

		public static MainImage getFromRms(string nameImg)
		{
			string filename = mGraphics.zoomLevel + "ImgByName_" + nameImg;
			MainImage result = null;
			sbyte[] array = Rms.loadRMS(filename);
			if (array == null)
			{
				return result;
			}
			try
			{
				result = new MainImage();
				result.nFrame = array[0] > 0 ? array[0] : (sbyte)1;
				result.img = Image.createImage(array, 1, array.Length - 1);
				_ = result.img;
				return result;
			}
			catch (Exception)
			{
				return null;
			}
		}

		public static void saveRMS(string nameImg, sbyte nFrame, sbyte[] data)
		{
			string key = mGraphics.zoomLevel + "ImgByName_" + nameImg;
			try
			{
				sbyte[] encoded = new sbyte[data.Length + 1];
				encoded[0] = nFrame > 0 ? nFrame : (sbyte)1;
				Buffer.BlockCopy(data, 0, encoded, 1, data.Length);
				Rms.saveRMS(key, encoded);
			}
			catch (Exception ex)
			{
				Debug.LogWarning("Could not cache named texture " + nameImg + ": " + ex.Message);
			}
		}

		public static void checkDelHash(MyHashTable hash, int minute, bool isTrue)
		{
			MyVector myVector = new MyVector("checkDelHash");
			if (isTrue)
			{
				hash.clear();
				return;
			}
			IDictionaryEnumerator enumerator = hash.GetEnumerator();
			while (enumerator.MoveNext())
			{
				MainImage mainImage = (MainImage)enumerator.Value;
				if (GameCanvas.timeNow / 1000 - mainImage.count > minute * 60)
				{
					string o = (string)enumerator.Key;
					myVector.addElement(o);
				}
			}
			for (int i = 0; i < myVector.size(); i++)
			{
				hash.remove((string)myVector.elementAt(i));
			}
		}
	}
}
