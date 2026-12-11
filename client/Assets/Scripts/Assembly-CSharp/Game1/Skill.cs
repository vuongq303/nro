using System.Diagnostics;
using System.Globalization;

namespace Game1
{
	public class Skill
	{
		public const sbyte ATT_STAND = 0;

		public const sbyte ATT_FLY = 1;

		public const sbyte SKILL_AUTO_USE = 0;

		public const sbyte SKILL_CLICK_USE_ATTACK = 1;

		public const sbyte SKILL_CLICK_USE_BUFF = 2;

		public const sbyte SKILL_CLICK_NPC = 3;

		public const sbyte SKILL_CLICK_LIVE = 4;

		public SkillTemplate template;

		public short skillId;

		public int point;

		public long powRequire;

		public int coolDown;

		private long lastUse;
		private long serverCooldownDeadline;
		private int serverCooldownDuration;
		private bool serverCooldownKnown;
		private long displayedCooldownTenths = -1;
		private int displayedCooldownZoom;
		private string cooldownLabel;
		private int cooldownLabelWidth;

		public long lastTimeUseThisSkill
		{
			get => lastUse;
			set
			{
				lastUse = value;
				serverCooldownKnown = false;
			}
		}

		public bool isOnCooldown() => remainingCooldown() > 0;

		internal void applyServerCooldown(int remainingMs)
		{
			serverCooldownDuration = System.Math.Max(0, remainingMs);
			serverCooldownDeadline = Stopwatch.GetTimestamp() + serverCooldownDuration * Stopwatch.Frequency / 1000;
			serverCooldownKnown = true;
		}

		private long remainingCooldown()
		{
			if (serverCooldownKnown)
			{
				long remaining = serverCooldownDeadline - Stopwatch.GetTimestamp();
				return remaining <= 0 ? 0 : 1 + (remaining - 1) * 1000 / Stopwatch.Frequency;
			}
			return lastUse <= 0 ? 0 : System.Math.Max(0, coolDown - System.Math.Max(0, mSystem.currentTimeMillis() - lastUse));
		}

		public int dx;

		public int dy;

		public int maxFight;

		public int manaUse;

		public SkillOption[] options;

		public bool paintCanNotUseSkill;

		public short damage;

		public string moreInfo;

		public short price;

		public short curExp;

		public string strCurExp()
		{
			if (curExp / 10 >= 100)
			{
				return "MAX";
			}
			if (curExp % 10 == 0)
			{
				return curExp / 10 + "%";
			}
			int num = curExp % 10;
			return curExp / 10 + "." + num % 10 + "%";
		}

		public string strTimeReplay()
		{
			if (coolDown % 1000 == 0)
			{
				return coolDown / 1000 + string.Empty;
			}
			int num = coolDown % 1000;
			return coolDown / 1000 + "." + ((num % 100 != 0) ? (num / 10) : (num / 100));
		}

		public long paint(int x, int y, mGraphics g)
		{
			SmallImage.drawSmallImage(g, template.iconId, x, y, 0, StaticObj.VCENTER_HCENTER);
			long remaining = remainingCooldown();
			if (remaining > 0)
			{
				g.setColor(2721889, 0.7f);
				if (paintCanNotUseSkill && GameCanvas.gameTick % 6 > 2)
				{
					g.setColor(876862);
				}
				long duration = serverCooldownKnown ? System.Math.Max(coolDown, serverCooldownDuration) : coolDown;
				int height = (int)((remaining * 20 + duration - 1) / duration);
				g.fillRect(x - 10, y + 10 - height, 20, height);
			}
			else
			{
				paintCanNotUseSkill = false;
			}
			return remaining;
		}

		internal void paintCooldownLabel(int x, int y, mGraphics g, long remaining)
		{
			mFont font = mFont.tahoma_7b_white;
			if (remaining <= 0 || font == null)
			{
				return;
			}

			// Keep sub-second casts readable and show whole seconds for longer cooldowns.
			long tenths = remaining < 1000 ? (remaining + 99) / 100 : (remaining + 999) / 1000 * 10;
			if (tenths != displayedCooldownTenths || displayedCooldownZoom != mGraphics.zoomLevel)
			{
				displayedCooldownTenths = tenths;
				displayedCooldownZoom = mGraphics.zoomLevel;
				cooldownLabel = formatCooldownLabel(tenths, font);
				cooldownLabelWidth = System.Math.Min(24, font.getWidth(cooldownLabel) + 4);
			}

			int textHeight = font.getHeight();
			int top = y + 10 - textHeight;
			g.setColor(0, 0.8f);
			g.fillRect(x - cooldownLabelWidth / 2, top - 1, cooldownLabelWidth, textHeight + 2);
			font.drawString(g, cooldownLabel, x, top, mFont.CENTER);
		}

		private static string formatCooldownLabel(long tenths, mFont font)
		{
			string seconds = (tenths / 10m).ToString("0.#", CultureInfo.InvariantCulture);
			string label = seconds + "s";
			if (font.getWidth(label) <= 20)
			{
				return label;
			}
			if (font.getWidth(seconds) <= 20)
			{
				return seconds;
			}
			long minutes = (tenths + 599) / 600;
			label = minutes.ToString(CultureInfo.InvariantCulture) + "m";
			return font.getWidth(label) <= 20 ? label : ((minutes + 59) / 60).ToString(CultureInfo.InvariantCulture) + "h";
		}
	}
}
