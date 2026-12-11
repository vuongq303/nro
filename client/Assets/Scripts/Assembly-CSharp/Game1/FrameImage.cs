namespace Game1
{
	public class FrameImage
	{
		public int frameWidth;

		public int frameHeight;

		public int nFrame = 1;

		public Image imgFrame;

		public int Id = -1;

		public int numWidth;

		public int numHeight;

		internal bool HasImage => imgFrame?.texture != null && frameWidth > 0 && frameHeight > 0;

		public FrameImage(int ID)
		{
			Id = ID;
			if ((uint)ID >= (uint)Effect_End.arrInfoEff.Length)
			{
				return;
			}
			short[] dimensions = Effect_End.arrInfoEff[ID];
			nFrame = System.Math.Max(1, (int)dimensions[2]);
			frameWidth = dimensions[0];
			frameHeight = dimensions[1] / nFrame;
			imgFrame = Effect_End.getImage(ID);
		}

		public FrameImage(Image img, int width, int height)
		{
			if (img?.texture != null && width > 0 && height > 0)
			{
				imgFrame = img;
				frameWidth = width;
				frameHeight = height;
				nFrame = System.Math.Max(1, img.getHeight() / height);
			}
		}

		public void drawFrame(int idx, int x, int y, int trans, int anchor, mGraphics g)
		{
			if (!HasImage)
			{
				return;
			}
			if ((uint)idx >= (uint)nFrame)
			{
				idx = nFrame - 1;
			}
			g.drawRegion(imgFrame, 0, idx * frameHeight, frameWidth, frameHeight, trans, x, y, anchor);
		}
	}
}
