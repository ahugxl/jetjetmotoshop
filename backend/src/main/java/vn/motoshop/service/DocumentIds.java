package vn.motoshop.service;

import java.nio.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.MessageDigest;
import java.util.*;

public final class DocumentIds {
  private DocumentIds() {}

  public static String of(String name) {
    try {
      UUID namespace = UUID.fromString("9d94baf4-b098-4cc9-a615-28ac7f6f514a");
      MessageDigest digest = MessageDigest.getInstance("SHA-1");
      digest.update(
          ByteBuffer.allocate(16)
              .putLong(namespace.getMostSignificantBits())
              .putLong(namespace.getLeastSignificantBits())
              .array());
      byte[] bytes = digest.digest(name.getBytes(StandardCharsets.UTF_8));
      bytes[6] = (byte) ((bytes[6] & 15) | 0x50);
      bytes[8] = (byte) ((bytes[8] & 63) | 0x80);
      ByteBuffer buffer = ByteBuffer.wrap(bytes);
      return new UUID(buffer.getLong(), buffer.getLong()).toString();
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
