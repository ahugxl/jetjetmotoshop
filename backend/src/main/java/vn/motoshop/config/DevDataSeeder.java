package vn.motoshop.config;

import java.time.Instant;
import java.util.*;
import java.util.List;
import org.springframework.boot.*;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.entity.Product;
import vn.motoshop.entity.ProductType;
import vn.motoshop.entity.ProductVariant;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.repository.ProductVariantRepository;

@Component
@Profile("dev")
public class DevDataSeeder implements ApplicationRunner {
  private final ProductRepository products;
  private final ProductDetailsRepository details;
  private final ProductVariantRepository stocks;
  private final TransactionTemplate transactions;

  public DevDataSeeder(
      ProductRepository products,
      ProductDetailsRepository details,
      ProductVariantRepository stocks,
      PlatformTransactionManager transactionManager) {
    this.products = products;
    this.details = details;
    this.stocks = stocks;
    this.transactions = new TransactionTemplate(transactionManager);
  }

  private void initializeDemoStock(Long productId) {
    transactions.executeWithoutResult(
        status -> {
          Product product = products.lockById(productId).orElseThrow();
          List<ProductVariant> rows =
              new ArrayList<>(stocks.findByProduct_IdAndActiveTrue(productId));
          for (ProductVariant stock : rows)
            if (stock.getColorCode() != null) return; // Never reset existing color stock.
          for (ProductVariant stock : rows) {
            stock.setActive(false);
            stock.setStockQuantity(0);
          }
          int total = product.getStockQuantity();
          String[] codes = {"black", "red"};
          int[] quantities = {total - total / 2, total / 2};
          for (int index = 0; index < codes.length; index++) {
            ProductVariant stock = new ProductVariant();
            stock.setProduct(product);
            stock.setSku(product.getSku() + "-" + codes[index]);
            stock.setName(codes[index]);
            stock.setColorName(codes[index]);
            stock.setPrice(product.getPrice());
            stock.setColorCode(codes[index]);
            stock.setStockQuantity(quantities[index]);
            stock.setActive(true);
            rows.add(stock);
          }
          stocks.saveAllAndFlush(rows);
        });
  }

  public void run(ApplicationArguments args) {
    if (details.count() == 0) {
      int page = 0;
      Page<Product> batch;
      do {
        batch = products.findAll(PageRequest.of(page++, 100, Sort.by("id")));
        List<ProductDetails> docs = new ArrayList<>();
        for (Product product : batch) {
          if (!product.getSku().startsWith("DEMO-")) continue;
          ProductDetails productDetails = new ProductDetails();
          productDetails.setId("product-" + product.getId());
          productDetails.setProductId(product.getId());
          productDetails.setDescription(
              "Sản phẩm minh họa hư cấu cho học tập; không phải giá hoặc thông số chính"
                  + " thức của hãng.");
          if (product.getProductType() == ProductType.MOTORBIKE) {
            productDetails.setSpecs(
                product.getCategory().getId() == 4
                    ? Map.of("motorPowerW", "1500", "battery", "Minh họa", "fuelType", "Điện")
                    : Map.of(
                        "engineCc",
                        "110",
                        "transmission",
                        "Tự động (demo)",
                        "weightKg",
                        "100",
                        "fuelType",
                        "Xăng"));
          } else {
            productDetails.setSpecs(
                product.getCategory().getId() == 5
                    ? Map.of("size", "L", "material", "ABS (demo)", "certification", "Minh họa")
                    : product.getCategory().getId() == 10
                        ? Map.of("viscosity", "10W-40", "volume", "1 lít (demo)")
                        : Map.of("material", "Vật liệu minh họa", "warranty", "6 tháng (demo)"));
            productDetails.setCompatibleModels(List.of((product.getId() - 21) % 20 + 1));
          }
          if (product.getProductType() == ProductType.MOTORBIKE) {
            productDetails.setDescription(
                "Xe minh họa phục vụ đi học, đi làm hằng ngày; chi phí vận hành thấp,"
                    + " gọn nhẹ, phù hợp sinh viên. Dữ liệu hư cấu, không phải thông số"
                    + " hãng.");
            productDetails.setFeatures(
                List.of("Tiết kiệm nhiên liệu trong tình huống demo", "Dễ di chuyển trong phố"));
          } else if (product.getCategory().getId() == 5) {
            productDetails.setDescription(
                "Trang bị bảo vệ đầu cho người đi xe, kính chắn hạn chế nước bắn, giữ"
                    + " tầm nhìn khi thời tiết ẩm ướt. Mô tả minh họa hư cấu.");
          }
          String art =
              product.getProductType() == ProductType.MOTORBIKE
                  ? "scooter"
                  : product.getCategory().getId() == 5 ? "helmet" : "accessory";
          productDetails.setColors(
              List.of(
                  new vn.motoshop.dto.ProductColor(
                      "Đen",
                      "black",
                      "#242831",
                      "/art/colors/" + art + "-black.svg",
                      List.of("/art/colors/" + art + "-black-detail.svg")),
                  new vn.motoshop.dto.ProductColor(
                      "Đỏ",
                      "red",
                      "#bc303b",
                      "/art/colors/" + art + "-red.svg",
                      List.of("/art/colors/" + art + "-red-detail.svg"))));
          if (productDetails.getFeatures().isEmpty())
            productDetails.setFeatures(List.of("Dữ liệu demo phục vụ môn học"));
          productDetails.setTags(List.of("demo"));
          initializeDemoStock(product.getId());
          docs.add(productDetails);
        }
        details.saveAll(docs);
      } while (batch.hasNext());
    }
  }
}
