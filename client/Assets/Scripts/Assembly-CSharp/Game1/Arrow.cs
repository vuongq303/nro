namespace Game1
{
	public class Arrow
	{
		public int life;

		public int ax;

		public int ay;

		public int axTo;

		public int ayTo;

		public int avx;

		public int avy;

		public int adx;

		public int ady;

		public Char charBelong;

		public Arrowpaint arrp;

		public static sbyte[] FRAME = new sbyte[25]
		{
			0, 1, 2, 1, 0, 1, 2, 1, 0, 1,
			2, 1, 0, 1, 2, 1, 0, 1, 2, 1,
			0, 1, 2, 1, 0
		};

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

		public Arrow(Char charBelong, Arrowpaint arrp)
		{
			this.charBelong = charBelong;
			this.arrp = arrp;
		}

		public void update()
		{
			Mob targetMob = charBelong.attackMobFocus();
			Char targetChar = charBelong.attackCharFocus();
			if (targetMob == null && targetChar == null)
			{
				endMe();
				return;
			}
			if (targetMob != null)
			{
				axTo = targetMob.x;
				ayTo = targetMob.y - targetMob.h / 4;
			}
			else if (targetChar != null)
			{
				axTo = targetChar.cx;
				ayTo = targetChar.cy - targetChar.ch / 4;
			}
			int num = axTo - ax;
			int num2 = ayTo - ay;
			int num3 = 5;
			int num4 = 4;
			if (num + num2 < 60)
			{
				num4 = 3;
			}
			else if (num + num2 < 30)
			{
				num4 = 2;
			}
			if (ax != axTo)
			{
				if (num > 0 && num < num3)
				{
					ax = axTo;
				}
				else if (num < 0 && num > -num3)
				{
					ax = axTo;
				}
				else
				{
					avx = axTo - ax << 2;
					adx += avx;
					ax += adx >> num4;
					adx &= 15;
				}
			}
			if (ay != ayTo)
			{
				if (num2 > 0 && num2 < num3)
				{
					ay = ayTo;
				}
				else if (num2 < 0 && num2 > -num3)
				{
					ay = ayTo;
				}
				else
				{
					avy = ayTo - ay << 2;
					ady += avy;
					ay += ady >> num4;
					ady &= 15;
				}
			}
			int num5 = 0;
			int num6 = 0;
			int num7 = 0;
			int num8 = 0;
			if (targetMob != null)
			{
				num5 = axTo - targetMob.w / 4;
				num7 = axTo + targetMob.w / 4;
				num6 = ayTo - targetMob.h / 4;
				num8 = ayTo + targetMob.h / 4;
			}
			else if (targetChar != null)
			{
				num5 = axTo - targetChar.cw / 4;
				num7 = axTo + targetChar.cw / 4;
				num6 = ayTo - targetChar.ch / 4;
				num8 = ayTo + targetChar.ch / 4;
			}
			if (life > 0)
			{
				life--;
			}
			if (life == 0 || (ax >= num5 && ax <= num7 && ay >= num6 && ay <= num8))
			{
				endMe();
			}
		}

		private void endMe()
		{
			charBelong.arr = null;
			ax = (ay = (axTo = (ayTo = (avx = (avy = (adx = (ady = 0)))))));
			charBelong.setAttack();
			if (charBelong.me)
			{
				charBelong.saveLoadPreviousSkill();
			}
		}

		public void paint(mGraphics g)
		{
			if (arrp?.imgId == null)
			{
				return;
			}
			int dx = axTo - ax;
			int num = ayTo - ay;
			int num2 = findDirIndexFromAngle(Res.angle(dx, -num));
			int frame = FRAME[num2];
			if ((uint)frame < (uint)arrp.imgId.Length)
			{
				SmallImage.drawSmallImage(g, arrp.imgId[frame], ax, ay, TRANSFORM[num2], mGraphics.VCENTER | mGraphics.HCENTER);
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
	}
}
