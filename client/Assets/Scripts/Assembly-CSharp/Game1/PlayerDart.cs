namespace Game1
{
	public class PlayerDart
	{
		private const int MaxLifetimeTicks = 160;

		public Char charBelong;

		public DartInfo info;

		public MyVector darts = new MyVector();

		public int angle;

		public int vx;

		public int vy;

		public int va;

		public int x;

		public int y;

		public int z;

		private int life;

		private int dx;

		private int dy;

		public bool isActive = true;

		public bool isSpeedUp;

		public SkillPaint skillPaint;

		public PlayerDart(Char charBelong, int dartType, SkillPaint sp, int x, int y)
		{
			skillPaint = sp;
			this.charBelong = charBelong;
			info = DartInfo.fromCatalog(dartType);
			va = info?.initialSpeed() ?? 0;
			this.x = x;
			this.y = y;
			IMapObject mapObject = (IMapObject)charBelong.attackMobFocus() ?? charBelong.attackCharFocus();
			if (mapObject != null && info != null)
			{
				setAngle(Res.angle(mapObject.getX() - x, mapObject.getY() - y));
			}
		}

		public void setAngle(int angle)
		{
			this.angle = angle;
			vx = va * Res.cos(angle) >> 10;
			vy = va * Res.sin(angle) >> 10;
		}

		public void update()
		{
			if (!isActive)
			{
				return;
			}
			Char targetChar = charBelong.attackCharFocus();
			IMapObject mapObject2 = (IMapObject)charBelong.attackMobFocus() ?? targetChar;
			if (mapObject2 == null || info == null || ++life >= MaxLifetimeTicks)
			{
				endMe();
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
				int num = ((charBelong.getX() <= mapObject2.getX()) ? (-10) : 10);
				dx = mapObject2.getX() + num - x;
				dy = mapObject2.getY() - mapObject2.getH() / 2 - y;
				if (Res.abs(dx) < 20 && Res.abs(dy) < 20)
				{
					try
					{
						if (targetChar != null && targetChar.me)
						{
							targetChar.doInjure(targetChar.damHP, 0L, targetChar.isCrit, targetChar.isMob);
						}
					}
					finally
					{
						endMe();
					}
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

		private void endMe()
		{
			isActive = false;
			bool charged = charBelong.isUseSkillAfterCharge;
			try
			{
				charBelong.setAttack();
				if (charBelong.me)
				{
					charBelong.saveLoadPreviousSkill();
				}
				if (charged)
				{
					GameScr.gI().activeSuperPower(x, y);
				}
				else if (x >= GameScr.cmx && x <= GameScr.cmx + GameCanvas.w)
				{
					SoundMn.gI().explode_1();
				}
			}
			finally
			{
				darts.removeAllElements();
				if (ReferenceEquals(charBelong.dart, this))
				{
					if (charged)
					{
						charBelong.isUseSkillAfterCharge = false;
						if (charBelong.isLockMove && charBelong.me && charBelong.statusMe != 14 && charBelong.statusMe != 5)
						{
							charBelong.isLockMove = false;
						}
					}
					charBelong.dart = null;
					charBelong.isCreateDark = false;
					charBelong.skillPaint = null;
					charBelong.skillPaintRandomPaint = null;
				}
			}
		}

		public void paint(mGraphics g)
		{
			if (!isActive || info == null)
			{
				return;
			}
			info.paint(g, darts, angle, x, y);
			g.setColor(16711680);
		}
	}
}
