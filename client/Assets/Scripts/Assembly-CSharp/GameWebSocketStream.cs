using System;
using System.IO;
using System.Net.WebSockets;
using System.Threading;

internal sealed class GameWebSocketStream : Stream
{
    private readonly ClientWebSocket socket = new ClientWebSocket();
    private readonly object readLock = new object();
    private readonly object writeLock = new object();
    private readonly byte[] readBuffer = new byte[8192];
    private readonly MemoryStream writeBuffer = new MemoryStream();

    private int readOffset;
    private int readLength;
    private bool endOfInput;
    private int disposed;

    public override bool CanRead => Volatile.Read(ref disposed) == 0;

    public override bool CanWrite => Volatile.Read(ref disposed) == 0;

    public override bool CanSeek => false;

    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    internal void Connect(Uri endpoint)
    {
        ThrowIfDisposed();
        using (var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(10)))
        {
            try
            {
                socket.ConnectAsync(endpoint, timeout.Token).GetAwaiter().GetResult();
            }
            catch (OperationCanceledException exception) when (timeout.IsCancellationRequested)
            {
                throw new IOException("Timed out connecting to the game WebSocket.", exception);
            }
        }
    }

    public override int Read(byte[] buffer, int offset, int count)
    {
        if (buffer == null)
        {
            throw new ArgumentNullException(nameof(buffer));
        }
        if (offset < 0)
        {
            throw new ArgumentOutOfRangeException(nameof(offset));
        }
        if (count < 0)
        {
            throw new ArgumentOutOfRangeException(nameof(count));
        }
        if (offset > buffer.Length - count)
        {
            throw new ArgumentException("Read exceeds the bounds of the buffer.");
        }

        lock (readLock)
        {
            ThrowIfDisposed();
            if (count == 0 || !FillReadBuffer())
            {
                return 0;
            }

            int size = Math.Min(count, readLength - readOffset);
            Buffer.BlockCopy(readBuffer, readOffset, buffer, offset, size);
            readOffset += size;
            return size;
        }
    }

    public override int ReadByte()
    {
        lock (readLock)
        {
            ThrowIfDisposed();
            return FillReadBuffer() ? readBuffer[readOffset++] : -1;
        }
    }

    private bool FillReadBuffer()
    {
        while (readOffset == readLength && !endOfInput)
        {
            WebSocketReceiveResult packet = socket.ReceiveAsync(new ArraySegment<byte>(readBuffer),
                CancellationToken.None).GetAwaiter().GetResult();
            if (packet.MessageType == WebSocketMessageType.Close)
            {
                endOfInput = true;
                break;
            }
            if (packet.MessageType != WebSocketMessageType.Binary)
            {
                socket.Abort();
                throw new IOException("The game WebSocket received a non-binary message.");
            }

            readOffset = 0;
            readLength = packet.Count;
        }
        return readOffset < readLength;
    }

    public override void Write(byte[] buffer, int offset, int count)
    {
        lock (writeLock)
        {
            ThrowIfDisposed();
            writeBuffer.Write(buffer, offset, count);
        }
    }

    public override void WriteByte(byte value)
    {
        lock (writeLock)
        {
            ThrowIfDisposed();
            writeBuffer.WriteByte(value);
        }
    }

    public override void Flush()
    {
        lock (writeLock)
        {
            ThrowIfDisposed();
            int size = (int)writeBuffer.Length;
            if (size == 0)
            {
                return;
            }

            using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(12));
            try
            {
                socket.SendAsync(new ArraySegment<byte>(writeBuffer.GetBuffer(), 0, size),
                    WebSocketMessageType.Binary, true, timeout.Token).GetAwaiter().GetResult();
            }
            finally
            {
                if (Volatile.Read(ref disposed) == 0)
                {
                    writeBuffer.SetLength(0);
                }
            }
        }
    }

    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

    public override void SetLength(long value) => throw new NotSupportedException();

    protected override void Dispose(bool disposing)
    {
        if (disposing && Interlocked.Exchange(ref disposed, 1) == 0)
        {
            // Cancel the pending I/O without waiting on the writer from Unity's main thread.
            socket.Abort();
            socket.Dispose();
        }
        base.Dispose(disposing);
    }

    private void ThrowIfDisposed()
    {
        if (Volatile.Read(ref disposed) != 0)
        {
            throw new ObjectDisposedException(nameof(GameWebSocketStream));
        }
    }
}
