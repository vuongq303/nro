using System;
using System.Threading;
using UnityEngine;

namespace Game1
{
    public class Rms
    {
        private static readonly object RequestLock = new object();

        private static Request pendingRequest;

        private sealed class Request
        {
            public string Name;
            public sbyte[] Data;
            public bool Write;
            public bool Completed;
        }

        public static void saveRMS(string filename, sbyte[] data)
        {
            if (Main.mainThreadName != null && Thread.CurrentThread.Name == Main.mainThreadName)
            {
                __saveRMS(filename, data);
            }
            else
            {
                RunOnMainThread(new Request { Name = filename, Data = data, Write = true });
            }
        }

        public static sbyte[] loadRMS(string filename)
        {
            if (Main.mainThreadName != null && Thread.CurrentThread.Name == Main.mainThreadName)
            {
                return __loadRMS(filename);
            }
            return RunOnMainThread(new Request { Name = filename });
        }

        public static string loadRMSString(string fileName)
        {
            sbyte[] array = loadRMS(fileName);
            if (array == null)
            {
                return null;
            }
            DataInputStream dataInputStream = new DataInputStream(array);
            try
            {
                string result = dataInputStream.readUTF();
                dataInputStream.close();
                return result;
            }
            catch (Exception ex)
            {
                Cout.println(ex.StackTrace);
            }
            return null;
        }

        public static byte[] convertSbyteToByte(sbyte[] var)
        {
            byte[] array = new byte[var.Length];
            for (int i = 0; i < var.Length; i++)
            {
                if (var[i] > 0)
                {
                    array[i] = (byte)var[i];
                }
                else
                {
                    array[i] = (byte)(var[i] + 256);
                }
            }
            return array;
        }

        public static void saveRMSString(string filename, string data)
        {
            DataOutputStream dataOutputStream = new DataOutputStream();
            try
            {
                dataOutputStream.writeUTF(data);
                saveRMS(filename, dataOutputStream.toByteArray());
                dataOutputStream.close();
            }
            catch (Exception ex)
            {
                Cout.println(ex.StackTrace);
            }
        }

        private static sbyte[] RunOnMainThread(Request request)
        {
            lock (RequestLock)
            {
                if (pendingRequest != null)
                {
                    Debug.LogWarning("RMS is busy: " + request.Name);
                    return null;
                }
                pendingRequest = request;
                Monitor.Wait(RequestLock, 2500);
                if (request.Completed)
                {
                    return request.Data;
                }
                if (pendingRequest == request)
                {
                    pendingRequest = null;
                }
                Debug.LogWarning("RMS request timed out: " + request.Name);
                return null;
            }
        }

        public static void update()
        {
            Request request;
            lock (RequestLock)
            {
                request = pendingRequest;
                if (request == null)
                {
                    return;
                }
            }
            try
            {
                if (request.Write)
                {
                    __saveRMS(request.Name, request.Data);
                }
                else
                {
                    request.Data = __loadRMS(request.Name);
                }
            }
            catch (Exception ex)
            {
                Debug.LogWarning("RMS request failed: " + request.Name + ": " + ex.Message);
            }
            finally
            {
                lock (RequestLock)
                {
                    request.Completed = true;
                    if (pendingRequest == request)
                    {
                        pendingRequest = null;
                        Monitor.Pulse(RequestLock);
                    }
                }
            }
        }

        public static int loadRMSInt(string file)
        {
            sbyte[] array = loadRMS(file);
            if (array == null || array.Length == 0)
            {
                return -1;
            }
            return array[0];
        }

        public static int loadRMSVersion(string file)
        {
            return loadRMSInt(file);
        }

        public static void saveRMSInt(string file, int x)
        {
            try
            {
                saveRMS(file, new sbyte[1] { (sbyte)x });
            }
            catch (Exception)
            {
            }
        }

        public static void saveRMSIntVersion(int x)
        {
            try
            {
                saveRMS("001000000011001000110011001000000100010100110010001000000011000000110011001000000100010100110010001000000011000100110011001000000100010000110010", new sbyte[1] { (sbyte)x });
            }
            catch (Exception)
            {
            }
        }

        private static void __saveRMS(string filename, sbyte[] data)
        {
            string value = ByteArrayToString(data);
            PlayerPrefs.SetString(filename + TabType.Tab1, value);
        }

        private static sbyte[] __loadRMS(string filename)
        {
            try
            {
                string value = PlayerPrefs.GetString(filename + TabType.Tab1);
                return value.Length == 0 ? null : StringToByteArray(value);
            }
            catch (Exception ex)
            {
                Debug.LogError("PARSE RMS STRING FAIL " + ex.StackTrace);
                return null;
            }
        }

        public static void clearAll()
        {
            PlayerPrefs.DeleteAll();
        }

        public static void DeleteStorage(string path)
        {
            PlayerPrefs.DeleteKey(path);
        }

        private static string ByteArrayToString(sbyte[] bytes)
        {
            if (bytes == null)
            {
                throw new ArgumentNullException(nameof(bytes));
            }

            const string digits = "0123456789ABCDEF";
            return string.Create(bytes.Length * 2, bytes, (chars, data) =>
            {
                for (int i = 0; i < data.Length; i++)
                {
                    byte value = unchecked((byte)data[i]);
                    chars[i * 2] = digits[value >> 4];
                    chars[i * 2 + 1] = digits[value & 15];
                }
            });
        }

        private static sbyte[] StringToByteArray(string hex)
        {
            if ((hex.Length & 1) != 0)
            {
                throw new FormatException("Incomplete hexadecimal byte.");
            }

            sbyte[] bytes = new sbyte[hex.Length / 2];
            for (int i = 0; i < bytes.Length; i++)
            {
                bytes[i] = unchecked((sbyte)((HexValue(hex[i * 2]) << 4) | HexValue(hex[i * 2 + 1])));
            }
            return bytes;
        }

        private static int HexValue(char digit)
        {
            if (digit >= '0' && digit <= '9')
            {
                return digit - '0';
            }
            if (digit >= 'A' && digit <= 'F')
            {
                return digit - 'A' + 10;
            }
            if (digit >= 'a' && digit <= 'f')
            {
                return digit - 'a' + 10;
            }
            throw new FormatException("Invalid hexadecimal digit.");
        }

        public static void deleteRecord(string name)
        {
            try
            {
                PlayerPrefs.DeleteKey(name);
            }
            catch (Exception ex)
            {
                Cout.println("loi xoa RMS --------------------------" + ex.ToString());
            }
        }

        public static void clearRMS()
        {
            deleteRecord("data");
            deleteRecord("dataVersion");
            deleteRecord("map");
            deleteRecord("mapVersion");
            deleteRecord("skill");
            deleteRecord("killVersion");
            deleteRecord("item");
            deleteRecord("itemVersion");
        }

        public static void saveIP(string strID)
        {
            saveRMSString("NRIPlink", strID);
        }

        public static string loadIP()
        {
            string text = loadRMSString("NRIPlink");
            if (text == null)
            {
                return null;
            }
            return text;
        }
    }
}
