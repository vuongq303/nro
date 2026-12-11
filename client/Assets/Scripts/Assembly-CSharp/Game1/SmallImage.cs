using System;
using System.Collections.Generic;
using Game1.Assets.src.e;
using UnityEngine;

namespace Game1
{
	public class SmallImage
	{
		internal const int MaxIconPacketBytes = 2 * 1024 * 1024;
		private const int IconSlots = short.MaxValue + 1;
		private const int RequestRetryMilliseconds = 5000;
		private const int MaxRequestsPerTick = 24;
		private const long StandardCacheBytes = 24 * 1024 * 1024;
		private const long LowCacheBytes = 8 * 1024 * 1024;
		private const int MaxCachedImages = 768;
		private static readonly Dictionary<int, LinkedListNode<CachedIcon>> cached = new Dictionary<int, LinkedListNode<CachedIcon>>();
		private static readonly LinkedList<CachedIcon> usage = new LinkedList<CachedIcon>();
		private static readonly Dictionary<int, int> requests = new Dictionary<int, int>();
		private static long cachedBytes;
		private static bool memoryHookInstalled;
		private static int requestTick = -1;
		private static int requestsThisTick;

		public static int[][] smallImg;
		public static SmallImage instance;
		public static Image[] imgbig;
		public static Small[] imgNew = new Small[IconSlots];
		public static Image imgEmpty;
		public static sbyte[] newSmallVersion;
		public static int smallCount;
		public static short maxSmall;

		private sealed class CachedIcon
		{
			public int id;
			public Image image;
			public long bytes;
		}

		public SmallImage()
		{
			readImage();
		}

		public static void loadBigRMS()
		{
			if (imgbig == null)
			{
				imgbig = new Image[5]
				{
					GameCanvas.loadImageRMS("/img/Big0.png"),
					GameCanvas.loadImageRMS("/img/Big1.png"),
					GameCanvas.loadImageRMS("/img/Big2.png"),
					GameCanvas.loadImageRMS("/img/Big3.png"),
					GameCanvas.loadImageRMS("/img/Big4.png")
				};
			}
		}

		public static void loadBigImage()
		{
			if (imgEmpty == null)
			{
				imgEmpty = Image.createRGBImage(new int[1], 1, 1, bl: true);
			}
			if (!memoryHookInstalled)
			{
				Application.lowMemory += trimForMemoryPressure;
				memoryHookInstalled = true;
			}
		}

		public static void init()
		{
			instance = new SmallImage();
		}

		public void readImage()
		{
			try
			{
				sbyte[] bytes = Rms.loadRMS("NR_image");
				if (bytes == null)
				{
					return;
				}
				DataInputStream input = new DataInputStream(bytes);
				int count = input.readShort();
				if (count < 0 || count > (bytes.Length - 2) / 9)
				{
					return;
				}
				int[][] atlas = new int[count][];
				for (int i = 0; i < count; i++)
				{
					atlas[i] = new int[] { input.readUnsignedByte(), input.readShort(), input.readShort(), input.readShort(), input.readShort() };
				}
				smallImg = atlas;
			}
			catch (Exception ex)
			{
				Cout.LogError3("Lỗi đọc danh mục hình: " + ex.Message);
			}
		}

		internal static void resetCache(sbyte[] versions)
		{
			if (versions == null || versions.Length > short.MaxValue)
			{
				return;
			}
			if (newSmallVersion != null)
			{
				for (LinkedListNode<CachedIcon> node = usage.First; node != null;)
				{
					LinkedListNode<CachedIcon> next = node.Next;
					int id = node.Value.id;
					if (id < newSmallVersion.Length && (id >= versions.Length || versions[id] != newSmallVersion[id]))
					{
						removeCached(node);
					}
					node = next;
				}
			}
			foreach (int id in requests.Keys)
			{
				imgNew[id] = null;
			}
			requests.Clear();
			newSmallVersion = versions;
			maxSmall = (short)versions.Length;
		}

		internal static void receiveImage(int id, sbyte[] bytes)
		{
			if (!validId(id))
			{
				return;
			}
			Image image = Image.createIcon(bytes);
			if (image != null)
			{
				store(id, image);
				requests.Remove(id);
			}
		}

		internal static bool validId(int id)
		{
			return id >= 0 && id < imgNew.Length;
		}

		private static void store(int id, Image image)
		{
			if (cached.TryGetValue(id, out LinkedListNode<CachedIcon> previous))
			{
				removeCached(previous);
			}
			long size = 4L * image.getRealImageWidth() * image.getRealImageHeight();
			CachedIcon entry = new CachedIcon { id = id, image = image, bytes = size };
			cached.Add(id, usage.AddLast(entry));
			cachedBytes += size;
			imgNew[id] = new Small(image, id);
			clearHastable();
		}

		private static void removeCached(LinkedListNode<CachedIcon> node)
		{
			CachedIcon icon = node.Value;
			usage.Remove(node);
			cached.Remove(icon.id);
			cachedBytes -= icon.bytes;
			imgNew[icon.id] = null;
			icon.image.releaseOwnedTexture();
		}

		public static void clearHastable()
		{
			trim(GameCanvas.lowGraphic ? LowCacheBytes : StandardCacheBytes, MaxCachedImages);
		}

		internal static void trimForMemoryPressure()
		{
			trim(LowCacheBytes / 2, MaxCachedImages / 4);
		}

		private static void trim(long bytes, int count)
		{
			// Keep the newest image, even if it is an unusually large standalone sprite.
			while (usage.Count > 1 && (cachedBytes > bytes || usage.Count > count))
			{
				removeCached(usage.First);
			}
			smallCount = usage.Count;
		}

		public static void createImage(int id)
		{
			if (!validId(id))
			{
				return;
			}
			if (imgNew[id] == null)
			{
				Image image = GameCanvas.loadImage("/SmallImage/Small" + id + ".png");
				if (image != null)
				{
					store(id, image);
					return;
				}
				imgNew[id] = new Small(imgEmpty, id);
			}
			if (cached.ContainsKey(id))
			{
				return;
			}
			int now = Environment.TickCount;
			if (!requests.TryGetValue(id, out int requestedAt) || unchecked(now - requestedAt) >= RequestRetryMilliseconds)
			{
				if (requestTick != GameCanvas.gameTick)
				{
					requestTick = GameCanvas.gameTick;
					requestsThisTick = 0;
				}
				if (requestsThisTick >= MaxRequestsPerTick)
				{
					return;
				}
				requestsThisTick++;
				requests[id] = now;
				Service.gI().requestIcon(id);
			}
		}

		private static Small getSmall(int id)
		{
			if (!validId(id))
			{
				return null;
			}
			if (cached.TryGetValue(id, out LinkedListNode<CachedIcon> node))
			{
				usage.Remove(node);
				usage.AddLast(node);
			}
			else
			{
				createImage(id);
			}
			return imgNew[id];
		}

		internal static Image getCachedImage(int id)
		{
			Image image = getSmall(id)?.img;
			return image == imgEmpty ? null : image;
		}

		private static Image atlasImage(int id, out int[] region)
		{
			region = null;
			if (imgbig == null || smallImg == null || id < 0 || id >= smallImg.Length)
			{
				return null;
			}
			region = smallImg[id];
			if (region == null || region.Length < 5 || region[0] < 0 || region[0] >= imgbig.Length
				|| region[1] < 0 || region[1] >= 256 || region[2] < 0 || region[2] >= 256
				|| region[3] <= 0 || region[3] >= 256 || region[4] <= 0 || region[4] >= 256)
			{
				return null;
			}
			return imgbig[region[0]];
		}

		public static void drawSmallImage(mGraphics g, int id, int x, int y, int transform, int anchor)
		{
			Image atlas = atlasImage(id, out int[] region);
			if (atlas != null && atlas.texture != null)
			{
				g.drawRegion(atlas, region[1], region[2], region[3], region[4], transform, x, y, anchor);
			}
			else if (smallImg != null || imgbig == null || GameCanvas.currentScreen != GameScr.gI())
			{
				getSmall(id)?.paint(g, transform, x, y, anchor);
			}
		}

		public static void drawSmallImage(mGraphics g, int id, int f, int x, int y, int w, int h, int transform, int anchor)
		{
			Image atlas = atlasImage(id, out int[] region);
			if (atlas != null && atlas.texture != null && region[0] != 4)
			{
				g.drawRegion(atlas, 0, f * w, w, h, transform, x, y, anchor);
			}
			else if (smallImg != null || imgbig == null || GameCanvas.currentScreen != GameScr.gI())
			{
				getSmall(id)?.paint(g, transform, f, x, y, w, h, anchor);
			}
		}

		public static void update()
		{
			if (GameCanvas.gameTick % 120 == 0)
			{
				clearHastable();
			}
		}
	}
}
