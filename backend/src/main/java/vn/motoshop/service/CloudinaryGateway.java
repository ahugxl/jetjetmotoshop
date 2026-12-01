package vn.motoshop.service;

public interface CloudinaryGateway {
  record Uploaded(String publicId, String url, long bytes, int width, int height, String format) {}

  Uploaded upload(byte[] bytes, String publicId);
}
