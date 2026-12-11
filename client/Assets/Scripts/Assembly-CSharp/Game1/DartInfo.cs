namespace Game1
{
	public class DartInfo
	{
		private const int MaxUpdatesPerTick = 16;
		private const int MaxTrailFrames = 32;
		private const int MaxInitialSpeed = 16_384;

		public short id;

		public short[][] head;

		public short[][] headBorder;

		public short[] tail;

		public short[] tailBorder;

		public short[] xd1;

		public short[] xd2;

		public short xdPercent;

		public short nUpdate;

		public int va;

		public short loop;

		internal static DartInfo fromCatalog(int dartType)
		{
			DartInfo[] catalog = GameScr.darts;
			return catalog != null && (uint)dartType < (uint)catalog.Length ? catalog[dartType] : null;
		}

		internal int updatesPerTick()
		{
			return System.Math.Max(1, System.Math.Min(MaxUpdatesPerTick, (int)nUpdate));
		}

		internal int initialSpeed()
		{
			return System.Math.Max(0, System.Math.Min(MaxInitialSpeed, va));
		}

		internal int tailFrames()
		{
			return System.Math.Min(MaxTrailFrames, tail?.Length ?? 0);
		}

		internal void ageTrail(MyVector trail)
		{
			int length = tailFrames();
			for (int i = trail.size() - 1; i >= 0; i--)
			{
				SmallDart point = (SmallDart)trail.elementAt(i);
				if (++point.index >= length)
				{
					trail.removeElementAt(i);
				}
			}
		}

		internal void paint(mGraphics graphics, MyVector trail, int angle, int x, int y)
		{
			int direction = MonsterDart.findDirIndexFromAngle(360 - angle);
			int frame = MonsterDart.FRAME[direction];
			int transform = MonsterDart.TRANSFORM[direction];
			int count = trail.size();
			for (int i = count / 2; i < count; i++)
			{
				paintTrail(graphics, tailBorder, (SmallDart)trail.elementAt(i));
			}
			paintHead(graphics, headBorder, frame, x, y, transform);
			for (int i = 0; i < count; i++)
			{
				paintTrail(graphics, tail, (SmallDart)trail.elementAt(i));
			}
			paintHead(graphics, head, frame, x, y, transform);
			short[] particles = GameCanvas.gameTick % 2 == 0 ? xd1 : xd2;
			if (particles == null || xdPercent <= 0)
			{
				return;
			}
			for (int i = 0; i < count; i++)
			{
				if (Res.abs(MonsterDart.r.nextInt(100)) < xdPercent)
				{
					paintTrail(graphics, particles, (SmallDart)trail.elementAt(i));
				}
			}
		}

		private static void paintTrail(mGraphics graphics, short[] frames, SmallDart point)
		{
			if (frames != null && (uint)point.index < (uint)frames.Length)
			{
				SmallImage.drawSmallImage(graphics, frames[point.index], point.x, point.y, 0, 3);
			}
		}

		private static void paintHead(mGraphics graphics, short[][] sequence, int frame, int x, int y, int transform)
		{
			if (sequence == null || sequence.Length == 0)
			{
				return;
			}
			short[] directions = sequence[(int)((uint)GameCanvas.gameTick % (uint)sequence.Length)];
			if (directions != null && (uint)frame < (uint)directions.Length)
			{
				SmallImage.drawSmallImage(graphics, directions[frame], x, y, transform, 3);
			}
		}
	}
}
