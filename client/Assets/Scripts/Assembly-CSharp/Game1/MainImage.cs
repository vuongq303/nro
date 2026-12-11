namespace Game1
{
	public class MainImage
	{
		public Image img;

		public long count = -1L;

		public int idImage;

		internal int? lastRequestTick;

		public sbyte nFrame = 1;

		public long timeUse = mSystem.currentTimeMillis();

		public MainImage()
		{
		}

		public MainImage(Image im, sbyte nFrame)
		{
			img = im;
			count = 0L;
			this.nFrame = nFrame;
		}
	}
}
