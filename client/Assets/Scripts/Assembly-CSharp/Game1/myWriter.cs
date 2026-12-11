using System;
using System.Text;

namespace Game1
{
	public class myWriter
	{
		public sbyte[] buffer = new sbyte[2048];

		private int posWrite;

		public myWriter()
		{
		}

		public myWriter(int len)
		{
			buffer = new sbyte[len];
		}

		public void writeSByte(sbyte value)
		{
			checkLenght(1);
			buffer[posWrite++] = value;
		}

		public void writeSByteUncheck(sbyte value)
		{
			buffer[posWrite++] = value;
		}

		public void writeByte(sbyte value)
		{
			writeSByte(value);
		}

		public void writeByte(int value)
		{
			writeSByte((sbyte)value);
		}

		public void writeChar(char value)
		{
			writeSByte(0);
			writeSByte((sbyte)value);
		}

		public void writeSByte(sbyte[] value)
		{
			write(ref value, 0, value.Length);
		}

		public void writeShort(short value)
		{
			checkLenght(2);
			for (int num = 1; num >= 0; num--)
			{
				writeSByteUncheck((sbyte)(value >> num * 8));
			}
		}

		public void writeShort(int value)
		{
			checkLenght(2);
			short num = (short)value;
			for (int num2 = 1; num2 >= 0; num2--)
			{
				writeSByteUncheck((sbyte)(num >> num2 * 8));
			}
		}

		public void writeInt(int value)
		{
			checkLenght(4);
			for (int num = 3; num >= 0; num--)
			{
				writeSByteUncheck((sbyte)(value >> num * 8));
			}
		}

		public void writeBoolean(bool value)
		{
			writeSByte((sbyte)(value ? 1 : 0));
		}

		public void writeUTF(string value)
		{
			byte[] bytes = Encoding.UTF8.GetBytes(value);
			if (bytes.Length > ushort.MaxValue)
			{
				throw new ArgumentException("The UTF-8 value exceeds the two-byte length field.", nameof(value));
			}
			checkLenght(bytes.Length + 2);
			writeShort(bytes.Length);
			Buffer.BlockCopy(bytes, 0, buffer, posWrite, bytes.Length);
			posWrite += bytes.Length;
		}

		public void write(ref sbyte[] data, int arg1, int arg2)
		{
			if (data == null || arg2 <= 0)
			{
				return;
			}
			checkLenght(arg2);
			Array.Copy(data, arg1, buffer, posWrite, arg2);
			posWrite += arg2;
		}

		public void write(sbyte[] value)
		{
			writeSByte(value);
		}

		public sbyte[] getData()
		{
			if (posWrite <= 0)
			{
				return null;
			}
			sbyte[] array = new sbyte[posWrite];
			Array.Copy(buffer, array, posWrite);
			return array;
		}

		public void checkLenght(int ltemp)
		{
			int requiredLength = checked(posWrite + ltemp);
			if (requiredLength > buffer.Length)
			{
				Array.Resize(ref buffer, System.Math.Max(requiredLength, System.Math.Max(1024, buffer.Length * 2)));
			}
		}

		public void Close()
		{
			buffer = null;
		}
	}
}
