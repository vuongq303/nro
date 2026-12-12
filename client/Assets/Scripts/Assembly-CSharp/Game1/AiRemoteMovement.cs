using System.Diagnostics;

namespace Game1
{
	internal enum AiMoveMode : byte
	{
		Walk,
		Jump,
		Fall,
		Fly,
		Stop
	}

	internal sealed class AiRemoteMovement
	{
		private const int Capacity = 8;
		private const int SnapDistance = 112;
		private const int MaxTimeLead = 160;
		private const byte Marker = 0x41;
		private readonly Point[] points = new Point[Capacity];
		private int count;
		private int interval;
		private long lastArrival;
		private long playback = long.MinValue;

		internal struct Point
		{
			internal int X;
			internal int Y;
			internal int Direction;
			internal long Time;
			internal AiMoveMode Mode;
		}

		internal static long Now => (long)(Stopwatch.GetTimestamp() * (1000.0 / Stopwatch.Frequency));

		internal bool Active => count != 0;

		internal static bool ReadExtension(myReader reader, out AiMoveMode mode, out int expectedInterval)
		{
			mode = AiMoveMode.Stop;
			expectedInterval = 0;
			if (reader.available() != 3 || reader.readUnsignedByte() != Marker)
			{
				return false;
			}
			byte code = reader.readUnsignedByte();
			int milliseconds = reader.readUnsignedByte();
			if (code > (byte)AiMoveMode.Stop || milliseconds < 50 || milliseconds > 250)
			{
				return false;
			}
			mode = (AiMoveMode)code;
			expectedInterval = milliseconds;
			return true;
		}

		internal void Push(int x, int y, AiMoveMode mode, int expectedInterval, long now, int displayX, int displayY)
		{
			Point previous = count == 0 ? new Point { X = displayX, Y = displayY } : points[count - 1];
			bool snap = IsFar(x, y, previous.X, previous.Y);
			if (snap || (count > 0 && now - lastArrival > System.Math.Max(450, expectedInterval * 3)))
			{
				Clear();
			}
			// Keep short TCP bursts on a movement timeline that spans real rendered frames.
			int minSpacing = expectedInterval / 2;
			long time = count == 0 ? now : System.Math.Max(now, previous.Time + minSpacing);
			if (time - now > MaxTimeLead)
			{
				// Recover from an old backlog from the displayed position without extending the playback delay.
				Clear();
				snap = IsFar(x, y, displayX, displayY);
				time = now;
			}
			long dx = (long)x - (count == 0 ? displayX : previous.X);
			if (count == 0 && !snap && (x != displayX || y != displayY))
			{
				points[count++] = new Point { X = displayX, Y = displayY, Time = now - PlaybackDelay(expectedInterval), Mode = AiMoveMode.Stop };
			}
			if (count == Capacity)
			{
				System.Array.Copy(points, 1, points, 0, --count);
			}
			points[count++] = new Point
			{
				X = x,
				Y = y,
				Time = time,
				Direction = dx == 0 ? previous.Direction : dx > 0 ? 1 : -1,
				Mode = mode
			};
			interval = expectedInterval;
			lastArrival = now;
		}

		internal Point Latest => points[count - 1];

		internal Point Sample(long now)
		{
			// Keep a little more than one packet in hand, while limiting display latency.
			playback = System.Math.Max(playback, now - PlaybackDelay(interval));
			int passed = 0;
			while (passed + 1 < count && points[passed + 1].Time <= playback)
			{
				passed++;
			}
			if (passed > 0)
			{
				count -= passed;
				System.Array.Copy(points, passed, points, 0, count);
			}
			Point start = points[0];
			if (count == 1)
			{
				if (start.Mode == AiMoveMode.Walk || playback - start.Time >= interval)
				{
					start.Mode = AiMoveMode.Stop;
				}
				return start;
			}
			if (playback < start.Time)
			{
				return start;
			}
			Point end = points[1];
			double portion = (double)(playback - start.Time) / (end.Time - start.Time);
			if (end.Mode == AiMoveMode.Stop)
			{
				end.Mode = start.Mode;
			}
			if (start.X == end.X && start.Y == end.Y && end.Mode == AiMoveMode.Walk)
			{
				end.Mode = AiMoveMode.Stop;
			}
			end.X = start.X + (int)System.Math.Round((end.X - start.X) * portion);
			end.Y = start.Y + (int)System.Math.Round((end.Y - start.Y) * portion);
			return end;
		}

		private static int PlaybackDelay(int milliseconds)
		{
			return System.Math.Min(180, milliseconds + 20);
		}

		private static bool IsFar(int x, int y, int startX, int startY)
		{
			long dx = (long)x - startX;
			long dy = (long)y - startY;
			return System.Math.Abs(dx) > SnapDistance || System.Math.Abs(dy) > SnapDistance
				|| dx * dx + dy * dy > SnapDistance * SnapDistance;
		}

		internal void Clear()
		{
			count = 0;
			playback = long.MinValue;
		}
	}
}
