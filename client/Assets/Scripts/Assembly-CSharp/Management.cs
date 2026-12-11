using System;
using System.Collections;
using UnityEngine;
using UnityEngine.Networking;

public class Management
{
    private const int ServerConfigTimeoutSeconds = 10;

    public static bool isLogo = true;

    public const string ServerConfigUrl = "https://save-caf38-default-rtdb.firebaseio.com/.json";
    public const string GameServerName = "NRO Local";
    public const short GameServerPort = 14445;

    public static string GameServerAddress { get; private set; }

    public static string LinkWeb = "@godmobi";

    public static IEnumerator LoadServerConfig(Action onLoaded, Action<string> onFailed)
    {
        using (UnityWebRequest request = UnityWebRequest.Get(ServerConfigUrl))
        {
            request.timeout = ServerConfigTimeoutSeconds;
            request.SetRequestHeader("Cache-Control", "no-cache");
            float deadline = Time.realtimeSinceStartup + ServerConfigTimeoutSeconds;
            UnityWebRequestAsyncOperation operation = request.SendWebRequest();
            while (!operation.isDone && Time.realtimeSinceStartup < deadline)
            {
                yield return null;
            }

            if (!operation.isDone)
            {
                request.Abort();
                onFailed("Không tải được cấu hình máy chủ. Kiểm tra kết nối mạng rồi thử lại.");
                yield break;
            }

            if (request.result != UnityWebRequest.Result.Success)
            {
                Debug.LogWarning($"Server config request failed ({request.responseCode}): {request.error}");
                onFailed("Không tải được cấu hình máy chủ. Kiểm tra kết nối mạng rồi thử lại.");
                yield break;
            }

            string address = ReadServerAddress(request.downloadHandler.text);
            if (address == null)
            {
                onFailed("Trường ip trong cấu hình máy chủ cần chứa URL HTTPS hoặc địa chỉ máy chủ hợp lệ.");
                yield break;
            }

            GameServerAddress = address;
            onLoaded();
        }
    }

    private static string ReadServerAddress(string json)
    {
        if (string.IsNullOrWhiteSpace(json))
        {
            return null;
        }

        try
        {
            string address = JsonUtility.FromJson<ServerConfiguration>(json)?.ip?.Trim();
            if (string.IsNullOrEmpty(address))
            {
                return null;
            }

            if (Uri.TryCreate(address, UriKind.Absolute, out Uri uri)
                && (uri.Scheme == Uri.UriSchemeHttps || uri.Scheme == "wss")
                && uri.HostNameType != UriHostNameType.Unknown && !string.IsNullOrEmpty(uri.Host)
                && string.IsNullOrEmpty(uri.UserInfo) && string.IsNullOrEmpty(uri.Fragment))
            {
                // Cloudflare's TCP ingress streams game packets through a WSS upgrade.
                return new UriBuilder(uri) { Scheme = "wss", Port = uri.IsDefaultPort ? -1 : uri.Port }.Uri.AbsoluteUri;
            }

            return Uri.CheckHostName(address) == UriHostNameType.Unknown ? null : address.Trim('[', ']');
        }
        catch (ArgumentException)
        {
            return null;
        }
    }

    [Serializable]
    private sealed class ServerConfiguration
    {
        public string ip = null;
    }
}

