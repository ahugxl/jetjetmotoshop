# Kế hoạch gom package theo lớp

| File hiện tại | File mới |
|---|---|
| `backend/src/main/java/vn/motoshop/tracking/dto/EventType.java` | `backend/src/main/java/vn/motoshop/entity/EventType.java` |
| `backend/src/main/java/vn/motoshop/tracking/dto/TrackingRequest.java` | `backend/src/main/java/vn/motoshop/dto/TrackingRequest.java` |
| `backend/src/main/java/vn/motoshop/tracking/MongoTrackingPublisher.java` | `backend/src/main/java/vn/motoshop/service/MongoTrackingPublisher.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/ProfileBuilder.java` | `backend/src/main/java/vn/motoshop/service/ProfileBuilder.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/ProfileCalculator.java` | `backend/src/main/java/vn/motoshop/service/ProfileCalculator.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/ProfileScheduler.java` | `backend/src/main/java/vn/motoshop/service/ProfileScheduler.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingAnalyticsService.java` | `backend/src/main/java/vn/motoshop/service/TrackingAnalyticsService.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingDemoSeeder.java` | `backend/src/main/java/vn/motoshop/config/TrackingDemoSeeder.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingLock.java` | `backend/src/main/java/vn/motoshop/service/TrackingLock.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingProperties.java` | `backend/src/main/java/vn/motoshop/config/TrackingProperties.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingRateLimiter.java` | `backend/src/main/java/vn/motoshop/security/TrackingRateLimiter.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingRequestFilter.java` | `backend/src/main/java/vn/motoshop/security/TrackingRequestFilter.java` |
| `backend/src/main/java/vn/motoshop/tracking/service/TrackingService.java` | `backend/src/main/java/vn/motoshop/service/TrackingService.java` |
| `backend/src/main/java/vn/motoshop/tracking/TrackingPublisher.java` | `backend/src/main/java/vn/motoshop/service/TrackingPublisher.java` |
| `backend/src/main/java/vn/motoshop/recommendation/RecommendationRanker.java` | `backend/src/main/java/vn/motoshop/service/RecommendationRanker.java` |
| `backend/src/main/java/vn/motoshop/recommendation/RecommendationService.java` | `backend/src/main/java/vn/motoshop/service/RecommendationService.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatGuard.java` | `backend/src/main/java/vn/motoshop/security/ChatGuard.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatLimits.java` | `backend/src/main/java/vn/motoshop/security/ChatLimits.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatMemoryMongoRepository.java` | `backend/src/main/java/vn/motoshop/mongo/ChatMemoryMongoRepository.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatOwnership.java` | `backend/src/main/java/vn/motoshop/service/ChatOwnership.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatService.java` | `backend/src/main/java/vn/motoshop/service/ChatService.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ChatTurn.java` | `backend/src/main/java/vn/motoshop/service/ChatTurn.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/RagAdvisor.java` | `backend/src/main/java/vn/motoshop/service/RagAdvisor.java` |
| `backend/src/main/java/vn/motoshop/ai/chat/ToolBudgetAdvisor.java` | `backend/src/main/java/vn/motoshop/service/ToolBudgetAdvisor.java` |
| `backend/src/main/java/vn/motoshop/ai/config/GeminiConnectionConfig.java` | `backend/src/main/java/vn/motoshop/config/GeminiConnectionConfig.java` |
| `backend/src/main/java/vn/motoshop/ai/config/VectorConfig.java` | `backend/src/main/java/vn/motoshop/config/VectorConfig.java` |
| `backend/src/main/java/vn/motoshop/ai/config/VectorProperties.java` | `backend/src/main/java/vn/motoshop/config/VectorProperties.java` |
| `backend/src/main/java/vn/motoshop/ai/rag/ArticleIndexer.java` | `backend/src/main/java/vn/motoshop/service/ArticleIndexer.java` |
| `backend/src/main/java/vn/motoshop/ai/rag/DocumentIds.java` | `backend/src/main/java/vn/motoshop/service/DocumentIds.java` |
| `backend/src/main/java/vn/motoshop/ai/rag/IndexingService.java` | `backend/src/main/java/vn/motoshop/service/IndexingService.java` |
| `backend/src/main/java/vn/motoshop/ai/rag/ProductIndexer.java` | `backend/src/main/java/vn/motoshop/service/ProductIndexer.java` |
| `backend/src/main/java/vn/motoshop/ai/rag/SemanticSearchService.java` | `backend/src/main/java/vn/motoshop/service/SemanticSearchService.java` |
| `backend/src/main/java/vn/motoshop/ai/tools/OrderTools.java` | `backend/src/main/java/vn/motoshop/service/OrderTools.java` |
| `backend/src/main/java/vn/motoshop/ai/tools/ProductTools.java` | `backend/src/main/java/vn/motoshop/service/ProductTools.java` |
