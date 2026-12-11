using System.Collections.Generic;
using System.Globalization;
using UnityEngine;

namespace Game1
{
	internal static class ControlEffectTimer
	{
		private const int Padding = 5;
		private const int Gap = 4;
		private static readonly List<ActiveEffect> effects = new List<ActiveEffect>();

		public static void ApplySnapshot((string Name, int RemainingMilliseconds)[] snapshot)
		{
			effects.Clear();
			double now = Time.realtimeSinceStartupAsDouble;
			foreach ((string name, int remaining) in snapshot)
			{
				if (!string.IsNullOrWhiteSpace(name) && (remaining > 0 || remaining == -1))
				{
					effects.Add(new ActiveEffect(name, remaining == -1 ? double.PositiveInfinity : now + remaining / 1000d));
				}
			}
		}

		public static void Reset() => effects.Clear();

		public static void Paint(mGraphics g)
		{
			if (effects.Count == 0 || GameCanvas.panel?.isShow == true || GameCanvas.currentDialog != null
				|| ChatPopup.currChatPopup != null || ChatPopup.serverChatPopUp != null)
			{
				return;
			}

			double now = Time.realtimeSinceStartupAsDouble;
			for (int i = effects.Count - 1; i >= 0; i--)
			{
				if (effects[i].ExpiresAt <= now)
				{
					effects.RemoveAt(i);
				}
				else
				{
					effects[i].Measure(now);
				}
			}

			if (effects.Count == 0 || GameCanvas.w <= 2 * Padding)
			{
				return;
			}

			GameScr.resetTranslate(g);
			int rowHeight = System.Math.Max(16, mFont.tahoma_7b_white.getHeight() + 6);
			int y = System.Math.Min(78, System.Math.Max(48, (GameCanvas.h - rowHeight) / 2));
			int availableWidth = GameCanvas.w - 2 * Padding;
			int rowStart = 0;
			while (rowStart < effects.Count && y + rowHeight <= GameCanvas.h)
			{
				int rowEnd = rowStart + 1;
				int rowWidth = System.Math.Min(effects[rowStart].Width, availableWidth);
				while (rowEnd < effects.Count && rowWidth + Gap + effects[rowEnd].Width <= availableWidth)
				{
					rowWidth += Gap + effects[rowEnd].Width;
					rowEnd++;
				}

				int x = (GameCanvas.w - rowWidth) / 2;
				for (int i = rowStart; i < rowEnd; i++)
				{
					int width = System.Math.Min(effects[i].Width, availableWidth);
					effects[i].Paint(g, x, y, width, rowHeight);
					x += width + Gap;
				}
				y += rowHeight + Gap;
				rowStart = rowEnd;
			}
		}

		private sealed class ActiveEffect
		{
			public readonly double ExpiresAt;
			public int Width { get; private set; }

			private readonly string name;
			private int lastSeconds = int.MinValue;
			private int lastZoom;
			private string secondsText;

			public ActiveEffect(string name, double expiresAt)
			{
				this.name = name;
				ExpiresAt = expiresAt;
			}

			public void Measure(double now)
			{
				int seconds = double.IsPositiveInfinity(ExpiresAt) ? -1 : (int)System.Math.Ceiling(ExpiresAt - now);
				int zoom = mGraphics.zoomLevel;
				if (lastSeconds == seconds && lastZoom == zoom)
				{
					return;
				}
				lastSeconds = seconds;
				lastZoom = zoom;
				Width = 2 * Padding + mFont.tahoma_7b_white.getWidth(name);
				secondsText = seconds < 0 ? null : seconds.ToString(CultureInfo.InvariantCulture) + "s";
				if (secondsText != null)
				{
					Width += Gap + mFont.tahoma_7b_yellow.getWidth(secondsText);
				}
			}

			public void Paint(mGraphics g, int x, int y, int width, int height)
			{
				g.setColor(0x201923, 0.9f);
				g.fillRect(x, y, width, height);
				g.setColor(0xE3A03D);
				g.fillRect(x, y, 2, height);
				mFont.tahoma_7b_white.drawString(g, name, x + Padding, y + 3, mFont.LEFT);
				if (secondsText != null)
				{
					mFont.tahoma_7b_yellow.drawString(g, secondsText, x + width - Padding, y + 3, mFont.RIGHT);
				}
			}
		}
	}
}
