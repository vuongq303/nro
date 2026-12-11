using System;
using UnityEngine;

namespace Game1
{
	public class mFont
	{
		public static int LEFT = 0;

		public static int RIGHT = 1;

		public static int CENTER = 2;

		public static int RED = 0;

		public static int YELLOW = 1;

		public static int GREEN = 2;

		public static int FATAL = 3;

		public static int MISS = 4;

		public static int ORANGE = 5;

		public static int ADDMONEY = 6;

		public static int MISS_ME = 7;

		public static int FATAL_ME = 8;

		public static int HP = 9;

		public static int MP = 10;

		private int space;

		private Image imgFont;

		private string strFont;

		private int[][] fImages;

		private GUIStyle measurementStyle;

		private GUIContent measurementContent;

		private GUISkin drawSkin;

		private GUIStyle drawStyle;

		private static readonly Color[] numberColors =
		{
			Color.red, Color.yellow, Color.green, Color.white, rgbColor(40404), Color.red, Color.black
		};

		private static readonly Color[] numberOutlineColors =
		{
			rgbColor(6029312), rgbColor(7169025), rgbColor(7680), Color.black,
			rgbColor(9264), rgbColor(6029312), Color.white
		};

		public static int yAddFont;

		public static int[] colorJava = new int[31]
		{
			0, 16711680, 6520319, 16777215, 16755200, 5449989, 21285, 52224, 7386228, 16771788,
			0, 65535, 21285, 16776960, 5592405, 16742263, 33023, 8701737, 15723503, 7999781,
			16768815, 14961237, 4124899, 4671303, 16096312, 16711680, 16755200, 52224, 16777215, 6520319,
			16096312
		};

		public static mFont gI;

		public static mFont tahoma_7b_red;

		public static mFont tahoma_7b_blue;

		public static mFont tahoma_7b_white;

		public static mFont tahoma_7b_yellow;

		public static mFont tahoma_7b_yellowSmall;

		public static mFont tahoma_7b_dark;

		public static mFont tahoma_7b_green2;

		public static mFont tahoma_7b_green;

		public static mFont tahoma_7b_focus;

		public static mFont tahoma_7b_pink;

		public static mFont tahoma_7b_unfocus;

		public static mFont tahoma_7;

		public static mFont tahoma_7_blue1;

		public static mFont tahoma_7_blue1Small;

		public static mFont tahoma_7_green2;

		public static mFont tahoma_7_yellow;

		public static mFont tahoma_7_orange;

		public static mFont tahoma_7_grey;

		public static mFont tahoma_7_red;

		public static mFont tahoma_7_blue;

		public static mFont tahoma_7_green;

		public static mFont tahoma_7_white;

		public static mFont tahoma_8b;

		public static mFont number_yellow;

		public static mFont number_red;

		public static mFont number_green;

		public static mFont number_gray;

		public static mFont number_orange;

		public static mFont bigNumber_red;

		public static mFont bigNumber_While;

		public static mFont bigNumber_yellow;

		public static mFont bigNumber_green;

		public static mFont bigNumber_orange;

		public static mFont bigNumber_blue;

		public static mFont bigNumber_black;

		public static mFont nameFontRed;

		public static mFont nameFontYellow;

		public static mFont nameFontGreen;

		public static mFont tahoma_7_greySmall;

		public static mFont tahoma_7b_yellowSmall2;

		public static mFont tahoma_7b_green2Small;

		public static mFont tahoma_7_whiteSmall;

		public static mFont tahoma_7b_greenSmall;

		public Font myFont;

		private int height;

		private int wO;

		public Color color1 = Color.white;

		public Color color2 = Color.gray;

		public sbyte id;

		public int fstyle;

		public string st1 = "áàảãạăắằẳẵặâấầẩẫậéèẻẽẹêếềểễệíìỉĩịóòỏõọôốồổỗộơớờởỡợúùủũụưứừửữựýỳỷỹỵđÁÀẢÃẠĂẮẰẲẴẶÂẤẦẨẪẬÉÈẺẼẸÊẾỀỂỄỆÍÌỈĨỊÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢÚÙỦŨỤƯỨỪỬỮỰÝỲỶỸỴĐ";

		public string st2 = "\u00b8µ¶·¹\u00a8¾»¼½Æ©ÊÇÈÉËÐÌÎÏÑªÕÒÓÔÖÝ×ØÜÞãßáâä«èåæçé¬íêëìîóïñòô\u00adøõö÷ùýúûüþ®\u00b8µ¶·¹¡¾»¼½Æ¢ÊÇÈÉËÐÌÎÏÑ£ÕÒÓÔÖÝ×ØÜÞãßáâä¤èåæçé¥íêëìîóïñòô¦øõö÷ùýúûüþ§";

		public const string str = " 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW";

		private int yAdd;

		private string pathImage;

		public mFont(string strFont, string pathImage, string pathData, int space)
		{
			this.strFont = strFont;
			this.space = space;
			this.pathImage = pathImage;
			DataInputStream input = null;
			try
			{
				reloadImage();
				input = MyStream.readFile(pathData);
				if (input == null || input.available() < 2)
				{
					return;
				}
				int count = input.readShort();
				if (count <= 0 || count > input.available() / 8)
				{
					return;
				}
				int[][] glyphs = new int[count][];
				for (int i = 0; i < count; i++)
				{
					glyphs[i] = new int[] { input.readShort(), input.readShort(), input.readShort(), input.readShort() };
				}
				fImages = glyphs;
				setHeight(glyphs[count - 1][3]);
			}
			catch (Exception ex)
			{
				Cout.LogError("Could not load bitmap font " + pathData + ": " + ex.Message);
			}
			finally
			{
				input?.close();
			}
		}

		public mFont(sbyte id)
		{
			string text = "chelthm";
			if ((id > 0 && id < 10) || id == 19)
			{
				yAdd = 1;
				text = "barmeneb";
			}
			else if (id >= 10 && id <= 18)
			{
				text = "chelthm";
				yAdd = 2;
			}
			else if (id > 24)
			{
				text = "staccato";
			}
			this.id = id;
			text = "FontSys/x" + mGraphics.zoomLevel + "/" + text;
			myFont = (Font)Resources.Load(text);
			if (id < 25)
			{
				color1 = setColorFont(id);
				color2 = setColorFont(id);
			}
			else
			{
				color1 = bigColor(id);
				color2 = bigColor(id);
			}
			wO = getWidthExactOf("o");
		}

		public static void init()
		{
			if (mGraphics.zoomLevel == 1)
			{
				tahoma_7b_red = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_red.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_blue = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_blue.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_white = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_white.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_yellow = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_yellow.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_yellowSmall = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_yellow.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_dark = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_brown.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_green2 = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_green2.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_green = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_green.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_focus = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_focus.png", "/myfont/tahoma_7b", 0);
				tahoma_7b_unfocus = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7b_unfocus.png", "/myfont/tahoma_7b", 0);
				tahoma_7 = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7.png", "/myfont/tahoma_7", 0);
				tahoma_7_blue1 = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_blue1.png", "/myfont/tahoma_7", 0);
				tahoma_7_green2 = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_green2.png", "/myfont/tahoma_7", 0);
				tahoma_7_yellow = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_yellow.png", "/myfont/tahoma_7", 0);
				tahoma_7_orange = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_orange.png", "/myfont/tahoma_7", 0);
				tahoma_7_grey = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_grey.png", "/myfont/tahoma_7", 0);
				tahoma_7_red = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_red.png", "/myfont/tahoma_7", 0);
				tahoma_7_blue = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_blue.png", "/myfont/tahoma_7", 0);
				tahoma_7_green = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_green.png", "/myfont/tahoma_7", 0);
				tahoma_7_white = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_7_white.png", "/myfont/tahoma_7", 0);
				tahoma_8b = new mFont(" 0123456789+-*='_?.,<>/[]{}!@#$%^&*():aáàảãạâấầẩẫậăắằẳẵặbcdđeéèẻẽẹêếềểễệfghiíìỉĩịjklmnoóòỏõọôốồổỗộơớờởỡợpqrstuúùủũụưứừửữựvxyýỳỷỹỵzwAÁÀẢÃẠĂẰẮẲẴẶÂẤẦẨẪẬBCDĐEÉÈẺẼẸÊẾỀỂỄỆFGHIÍÌỈĨỊJKLMNOÓÒỎÕỌÔỐỒỔỖỘƠỚỜỞỠỢPQRSTUÚÙỦŨỤƯỨỪỬỮỰVXYÝỲỶỸỴZW", "/myfont/tahoma_8b.png", "/myfont/tahoma_8b", -1);
				number_yellow = new mFont(" 0123456789+-", "/myfont/number_yellow.png", "/myfont/number", 0);
				number_red = new mFont(" 0123456789+-", "/myfont/number_red.png", "/myfont/number", 0);
				number_green = new mFont(" 0123456789+-", "/myfont/number_green.png", "/myfont/number", 0);
				number_gray = new mFont(" 0123456789+-", "/myfont/number_gray.png", "/myfont/number", 0);
				number_orange = new mFont(" 0123456789+-", "/myfont/number_orange.png", "/myfont/number", 0);
				bigNumber_red = number_red;
				bigNumber_While = tahoma_7b_white;
				bigNumber_yellow = number_yellow;
				bigNumber_green = number_green;
				bigNumber_orange = number_orange;
				bigNumber_blue = tahoma_7_blue1;
				nameFontRed = tahoma_7_red;
				nameFontYellow = tahoma_7_yellow;
				nameFontGreen = tahoma_7_green;
				tahoma_7_greySmall = tahoma_7_grey;
				tahoma_7b_yellowSmall2 = tahoma_7_yellow;
				tahoma_7b_green2Small = tahoma_7b_green2;
				tahoma_7_whiteSmall = tahoma_7_white;
				tahoma_7b_greenSmall = tahoma_7b_green;
				tahoma_7_blue1Small = tahoma_7_blue1;
				return;
			}
			gI = new mFont(0);
			tahoma_7b_red = new mFont(1);
			tahoma_7b_blue = new mFont(2);
			tahoma_7b_white = new mFont(3);
			tahoma_7b_yellow = new mFont(4);
			tahoma_7b_yellowSmall = new mFont(4);
			tahoma_7b_dark = new mFont(5);
			tahoma_7b_green2 = new mFont(6);
			tahoma_7b_green = new mFont(7);
			tahoma_7b_focus = new mFont(8);
			tahoma_7b_unfocus = new mFont(9);
			tahoma_7 = new mFont(10);
			tahoma_7_blue1 = new mFont(11);
			tahoma_7_blue1Small = tahoma_7_blue1;
			tahoma_7_green2 = new mFont(12);
			tahoma_7_yellow = new mFont(13);
			tahoma_7_orange = new mFont(24);
			tahoma_7_grey = new mFont(14);
			tahoma_7_red = new mFont(15);
			tahoma_7_blue = new mFont(16);
			tahoma_7_green = new mFont(17);
			tahoma_7_white = new mFont(18);
			tahoma_8b = new mFont(19);
			number_yellow = new mFont(20);
			number_red = new mFont(21);
			number_green = new mFont(22);
			number_gray = new mFont(23);
			number_orange = new mFont(24);
			bigNumber_red = new mFont(25);
			bigNumber_yellow = new mFont(26);
			bigNumber_green = new mFont(27);
			bigNumber_While = new mFont(28);
			bigNumber_blue = new mFont(29);
			bigNumber_orange = new mFont(30);
			bigNumber_black = new mFont(31);
			nameFontRed = tahoma_7b_red;
			nameFontYellow = tahoma_7_yellow;
			nameFontGreen = tahoma_7_green;
			tahoma_7_greySmall = tahoma_7_grey;
			tahoma_7b_yellowSmall2 = tahoma_7_yellow;
			tahoma_7b_green2Small = tahoma_7b_green2;
			tahoma_7_whiteSmall = tahoma_7_white;
			tahoma_7b_greenSmall = tahoma_7b_green;
			yAddFont = 1;
			if (mGraphics.zoomLevel == 1)
			{
				yAddFont = -3;
			}
		}

		public void setHeight(int height)
		{
			this.height = height;
		}

		public Color setColor(int rgb) => rgbColor(rgb);

		private static Color rgbColor(int rgb)
		{
			int num = rgb & 0xFF;
			int num2 = (rgb >> 8) & 0xFF;
			float num3 = (rgb >> 16) & 0xFF;
			return new Color(b: (float)num / 256f, g: (float)num2 / 256f, r: num3 / 256f);
		}

		public Color bigColor(int id) => numberColors[id - 25];

		public void setColorByID(int ID)
		{
			color1 = setColor(colorJava[ID]);
			color2 = setColor(colorJava[ID]);
		}

		public void setTypePaint(mGraphics g, string st, int x, int y, int align, sbyte idFont)
		{
			sbyte colorByID = id;
			if (idFont > 0)
			{
				colorByID = idFont;
			}
			x--;
			if (id > 24)
			{
				paintNumber(g, st, x, y, align, numberOutlineColors[id - 25]);
				return;
			}
			else
			{
				setColorByID(colorByID);
			}
			_drawString(g, st, x, y - yAdd, align);
		}

		private void paintNumber(mGraphics g, string text, int x, int y, int align, Color outlineColor)
		{
			color1 = color2 = outlineColor;
			_drawString(g, text, x + 1, y, align);
			_drawString(g, text, x - 1, y, align);
			_drawString(g, text, x, y - 1, align);
			_drawString(g, text, x, y + 1, align);
			_drawString(g, text, x + 1, y + 1, align);
			_drawString(g, text, x + 1, y - 1, align);
			_drawString(g, text, x - 1, y - 1, align);
			_drawString(g, text, x - 1, y + 1, align);
			color1 = color2 = bigColor(id);
			_drawString(g, text, x, y - yAdd, align);
		}

		public Color setColorFont(sbyte id)
		{
			return setColor(colorJava[id]);
		}

		public void drawString(mGraphics g, string st, int x, int y, int align)
		{
			if (string.IsNullOrEmpty(st))
			{
				return;
			}
			if (mGraphics.zoomLevel == 1)
			{
				if (!hasBitmapFont())
				{
					_drawString(g, st, x, y, align);
					return;
				}
				int length = st.Length;
				int num = align switch
				{
					1 => x - getWidth(st), 
					0 => x, 
					_ => x - (getWidth(st) >> 1), 
				};
				for (int i = 0; i < length; i++)
				{
					int num2 = glyphIndex(st[i]);
					if (num2 > -1)
					{
						int x2 = fImages[num2][0];
						int num3 = fImages[num2][1];
						int w = fImages[num2][2];
						int num4 = fImages[num2][3];
						if (num3 + num4 > imgFont.texture.height)
						{
							num3 -= imgFont.texture.height;
							x2 = imgFont.texture.width / 2;
						}
						g.drawRegion(imgFont, x2, num3, w, num4, 0, num, y, 20);
					}
					num += fImages[num2][2] + space;
				}
			}
			else
			{
				setTypePaint(g, st, x, y, align, 0);
			}
		}

		public void drawStringBorder(mGraphics g, string st, int x, int y, int align)
		{
			if (mGraphics.zoomLevel == 1)
			{
				drawString(g, st, x, y, align);
			}
			else
			{
				setTypePaint(g, st, x, y, align, 0);
			}
		}

		public void drawStringBorder(mGraphics g, string st, int x, int y, int align, mFont font2)
		{
			if (mGraphics.zoomLevel == 1)
			{
				drawString(g, st, x, y, align, font2);
			}
			else
			{
				drawStringBd(g, st, x, y, align, font2);
			}
		}

		public void drawStringBd(mGraphics g, string st, int x, int y, int align, mFont font)
		{
			if (id > 24)
			{
				Color outline = font.id > 24 ? bigColor(font.id) : setColorFont(font.id);
				paintNumber(g, st, x - 1, y, align, outline);
				return;
			}
			setTypePaint(g, st, x - 1, y - 1, align, font.id);
			setTypePaint(g, st, x - 1, y + 1, align, font.id);
			setTypePaint(g, st, x + 1, y - 1, align, font.id);
			setTypePaint(g, st, x + 1, y + 1, align, font.id);
			setTypePaint(g, st, x, y - 1, align, font.id);
			setTypePaint(g, st, x, y + 1, align, font.id);
			setTypePaint(g, st, x + 1, y, align, font.id);
			setTypePaint(g, st, x - 1, y, align, font.id);
			setTypePaint(g, st, x, y, align, 0);
		}

		public void drawString(mGraphics g, string st, int x, int y, int align, mFont font)
		{
			if (string.IsNullOrEmpty(st))
			{
				return;
			}
			if (mGraphics.zoomLevel == 1)
			{
				if (!hasBitmapFont())
				{
					_drawString(g, st, x, y, align);
					return;
				}
				bool drawBitmapOutline = !GameCanvas.lowGraphic && font?.imgFont?.texture != null;
				int length = st.Length;
				int num = align switch
				{
					1 => x - getWidth(st), 
					0 => x, 
					_ => x - (getWidth(st) >> 1), 
				};
				for (int i = 0; i < length; i++)
				{
					int num2 = glyphIndex(st[i]);
					if (num2 > -1)
					{
						int x2 = fImages[num2][0];
						int num3 = fImages[num2][1];
						int w = fImages[num2][2];
						int num4 = fImages[num2][3];
						if (num3 + num4 > imgFont.texture.height)
						{
							num3 -= imgFont.texture.height;
							x2 = imgFont.texture.width / 2;
						}
						if (drawBitmapOutline)
						{
							g.drawRegion(font.imgFont, x2, num3, w, num4, 0, num + 1, y, 20);
							g.drawRegion(font.imgFont, x2, num3, w, num4, 0, num, y + 1, 20);
						}
						g.drawRegion(imgFont, x2, num3, w, num4, 0, num, y, 20);
					}
					num += fImages[num2][2] + space;
				}
			}
			else
			{
				setTypePaint(g, st, x, y + 1, align, font.id);
				setTypePaint(g, st, x, y, align, 0);
			}
		}

		public MyVector splitFontVector(string src, int lineWidth)
		{
			MyVector myVector = new MyVector();
			string text = string.Empty;
			for (int i = 0; i < src.Length; i++)
			{
				if (src[i] == '\n' || src[i] == '\b')
				{
					myVector.addElement(text);
					text = string.Empty;
					continue;
				}
				text += src[i];
				if (getWidth(text) > lineWidth)
				{
					int num = text.Length - 1;
					while (num >= 0 && text[num] != ' ')
					{
						num--;
					}
					if (num < 0)
					{
						num = text.Length - 1;
					}
					myVector.addElement(text.Substring(0, num));
					i = i - (text.Length - num) + 1;
					text = string.Empty;
				}
				if (i == src.Length - 1 && !text.Trim().Equals(string.Empty))
				{
					myVector.addElement(text);
				}
			}
			return myVector;
		}

		public string[] splitFontArray(string src, int lineWidth)
		{
			MyVector myVector = splitFontVector(src, lineWidth);
			string[] array = new string[myVector.size()];
			for (int i = 0; i < myVector.size(); i++)
			{
				array[i] = (string)myVector.elementAt(i);
			}
			return array;
		}

		public int getWidth(string s)
		{
			if (string.IsNullOrEmpty(s))
			{
				return 0;
			}
			if (mGraphics.zoomLevel == 1 && hasBitmapFont())
			{
				int num = 0;
				for (int i = 0; i < s.Length; i++)
				{
					int num2 = glyphIndex(s[i]);
					num += fImages[num2][2] + space;
				}
				return num;
			}
			return getWidthExactOf(s);
		}

		public int getWidthExactOf(string s)
		{
			if (string.IsNullOrEmpty(s))
			{
				return 0;
			}
			try
			{
				return (int)measure(s).x / mGraphics.zoomLevel;
			}
			catch (Exception ex)
			{
				Cout.LogError("GET WIDTH OF " + s + " FAIL.\n" + ex.Message + "\n" + ex.StackTrace);
				return getWidthNotExactOf(s);
			}
		}

		public int getWidthNotExactOf(string s)
		{
			return s.Length * wO / mGraphics.zoomLevel;
		}

		public int getHeight()
		{
			if (mGraphics.zoomLevel == 1 && hasBitmapFont())
			{
				return height;
			}
			if (height > 0)
			{
				return height / mGraphics.zoomLevel;
			}
			try
			{
				height = (int)measure("Adg").y + 2;
			}
			catch (Exception ex)
			{
				Cout.LogError("FAIL GET HEIGHT " + ex.StackTrace);
				height = 20;
			}
			return height / mGraphics.zoomLevel;
		}

		private Vector2 measure(string text)
		{
			measurementStyle ??= new GUIStyle();
			measurementContent ??= new GUIContent();
			measurementStyle.font = myFont;
			measurementContent.text = text;
			return measurementStyle.CalcSize(measurementContent);
		}

		private bool hasBitmapFont() => imgFont?.texture != null && fImages?.Length > 0 && !string.IsNullOrEmpty(strFont);

		private int glyphIndex(char value)
		{
			int index = strFont.IndexOf(value);
			return index >= 0 && index < fImages.Length ? index : 0;
		}

		public void _drawString(mGraphics g, string st, int x0, int y0, int align)
		{
			if (string.IsNullOrEmpty(st))
			{
				return;
			}
			GUISkin skin = GUI.skin;
			if (drawStyle == null || drawSkin != skin)
			{
				drawSkin = skin;
				drawStyle = new GUIStyle(skin.label);
			}
			drawStyle.font = myFont;
			switch (align)
			{
			case 1:
				x0 -= GameCanvas.w;
				drawStyle.alignment = TextAnchor.UpperRight;
				break;
			case 2:
			case 3:
				x0 -= GameCanvas.w / 2;
				drawStyle.alignment = TextAnchor.UpperCenter;
				break;
			default:
				drawStyle.alignment = TextAnchor.UpperLeft;
				break;
			}
			drawStyle.normal.textColor = color1;
			g.drawString(st, x0, y0 + yAddFont, drawStyle);
		}

		public void reloadImage()
		{
			if (mGraphics.zoomLevel == 1)
			{
				imgFont = GameCanvas.loadImage(pathImage);
			}
		}
	}
}
