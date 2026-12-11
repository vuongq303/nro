namespace Game1
{
	public class MonsterDart : Effect2
	{
		public int va;

		private readonly DartInfo info;

		private bool completed;

		public static MyRandom r = new MyRandom();

		public int angle;

		public int vx;

		public int vy;

		public int x;

		public int y;

		public int xTo;

		public int yTo;

		private int life;

		public bool isSpeedUp;

		public long dame;

		public long dameMp;

		public Char c;

		public bool isBoss;

		public MyVector darts = new MyVector();

		private int dx;

		private int dy;

		public static int[] ARROWINDEX = new int[18]
		{
			0, 15, 37, 52, 75, 105, 127, 142, 165, 195,
			217, 232, 255, 285, 307, 322, 345, 370
		};

		public static int[] TRANSFORM = new int[16]
		{
			0, 0, 0, 7, 6, 6, 6, 2, 2, 3,
			3, 4, 5, 5, 5, 1
		};

		public static sbyte[] FRAME = new sbyte[25]
		{
			0, 1, 2, 1, 0, 1, 2, 1, 0, 1,
			2, 1, 0, 1, 2, 1, 0, 1, 2, 1,
			0, 1, 2, 1, 0
		};

		public MonsterDart(int x, int y, bool isBoss, long dame, long dameMp, Char c, int dartType)
		{
			info = DartInfo.fromCatalog(dartType);
			this.x = x;
			this.y = y;
			this.isBoss = isBoss;
			this.dame = dame;
			this.dameMp = dameMp;
			this.c = c;
			va = info?.initialSpeed() ?? 0;
			if (c != null && info != null)
			{
				setAngle(Res.angle(c.cx - x, c.cy - y));
			}
			if (x >= GameScr.cmx && x <= GameScr.cmx + GameCanvas.w)
			{
				SoundMn.gI().mobKame(dartType);
			}
		}

		public void setAngle(int angle)
		{
			this.angle = angle;
			vx = va * Res.cos(angle) >> 10;
			vy = va * Res.sin(angle) >> 10;
		}

		public static void addMonsterDart(int x, int y, bool isBoss, long dame, long dameMp, Char c, int dartType)
		{
			Effect2.vEffect2.addElement(new MonsterDart(x, y, isBoss, dame, dameMp, c, dartType));
		}

		public override void update()
		{
			if (completed)
			{
				return;
			}
			if (info == null)
			{
				impact();
				return;
			}
			int updates = info.updatesPerTick();
			int tailFrames = info.tailFrames();
			for (int i = 0; i < updates; i++)
			{
				if (tailFrames != 0)
				{
					darts.addElement(new SmallDart(x, y));
				}
				dx = ((c == null) ? xTo : c.cx) - x;
				dy = ((c == null) ? yTo : c.cy) - 10 - y;
				int num = 60;
				if (TileMap.mapID == 0)
				{
					num = 600;
				}
				life++;
				if ((c != null && (c.statusMe == 5 || c.statusMe == 14)) || c == null)
				{
					x += (((c == null) ? xTo : c.cx) - x) / 2;
					y += (((c == null) ? yTo : c.cy) - y) / 2;
				}
				if ((Res.abs(dx) < 16 && Res.abs(dy) < 16) || life > num)
				{
					impact();
					return;
				}
				int num2 = Res.angle(dx, dy);
				if (Math.abs(num2 - angle) < 90 || (long)dx * dx + (long)dy * dy > 4096)
				{
					if (Math.abs(num2 - angle) < 15)
					{
						angle = num2;
					}
					else if ((num2 - angle >= 0 && num2 - angle < 180) || num2 - angle < -180)
					{
						angle = Res.fixangle(angle + 15);
					}
					else
					{
						angle = Res.fixangle(angle - 15);
					}
				}
				if (!isSpeedUp && va < 8192)
				{
					va += 1024;
				}
				vx = va * Res.cos(angle) >> 10;
				vy = va * Res.sin(angle) >> 10;
				dx += vx;
				int num3 = dx >> 10;
				x += num3;
				dx &= 1023;
				dy += vy;
				int num4 = dy >> 10;
				y += num4;
				dy &= 1023;
			}
			info.ageTrail(darts);
		}

		private void impact()
		{
			completed = true;
			Effect2.vEffect2.removeElement(this);
			darts.removeAllElements();
			if (c != null && c.charID >= 0 && dameMp != -1)
			{
				if (dameMp != -100)
				{
					c.doInjure(dame, dameMp, isCrit: false, isMob: true);
				}
				else
				{
					ServerEffect.addServerEffect(80, c, 1);
				}
			}
			if (dameMp != -100)
			{
				if (c != null)
				{
					ServerEffect.addServerEffect(81, c, 1);
				}
				if (x >= GameScr.cmx && x <= GameScr.cmx + GameCanvas.w)
				{
					SoundMn.gI().explode_2();
				}
			}
		}

		public static int findDirIndexFromAngle(int angle)
		{
			for (int i = 0; i < ARROWINDEX.Length - 1; i++)
			{
				if (angle >= ARROWINDEX[i] && angle <= ARROWINDEX[i + 1])
				{
					if (i >= 16)
					{
						return 0;
					}
					return i;
				}
			}
			return 0;
		}

		public override void paint(mGraphics g)
		{
			if (!completed)
			{
				info?.paint(g, darts, angle, x, y);
			}
		}
	}
}
