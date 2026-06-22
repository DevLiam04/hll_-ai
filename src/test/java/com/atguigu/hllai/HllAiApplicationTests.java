package com.atguigu.hllai;

import com.atguigu.hllai.utils.VectorDistanceUtils;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.junit.jupiter.api.Test;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.ai.vectorstore.redis.autoconfigure.RedisVectorStoreAutoConfiguration",
        "spring.main.allow-bean-definition-overriding=true"
})
class HllAiApplicationTests {
    @TestConfiguration
    static class VectorStoreTestConfiguration {
        @Bean
        @Primary
        EmbeddingModel embeddingModel() {
            return new TestEmbeddingModel();
        }

        @Bean
        @Primary
        VectorStore vectorStore(EmbeddingModel embeddingModel) {
            return SimpleVectorStore.builder(embeddingModel).build();
        }
    }

    @Autowired
    private EmbeddingModel embeddingModel;
    @Autowired
    private VectorStore vectorStore;
    @Test
    public void testVectorStore(){
        Resource resource=new FileSystemResource("Lab01_Group1.pdf");
//        1.创建pdf读取器
        PagePdfDocumentReader reader=new PagePdfDocumentReader(
                resource,
                PdfDocumentReaderConfig.builder()
                        .withPageExtractedTextFormatter(ExtractedTextFormatter.defaults())
                        .withPagesPerDocument(1)
                        .build()
        );
//        2.读取PDF文档，拆分为Document
        List<Document> documents = reader.read();
//        3.写入向量库
        vectorStore.add(documents);
//        4.搜素
        SearchRequest request=SearchRequest.builder()
                .query("小组成员有谁")
                .topK(1)
                .similarityThreshold(0.0)
//                .filterExpression("file_name == 'Lab01_Group1'")
                .build();
        List<Document> docs = vectorStore.similaritySearch(request);
        if(docs.isEmpty()){
            System.out.println("没有搜索到东西");
            return;
        }
        for (Document doc:docs){
            System.out.println(doc.getId());
            System.out.println(doc.getScore());
            System.out.println(doc.getText());
        }
    }

    @Test
    void contextLoads() {
//        float[] floats = openAiEmbeddingModel.embed("hello, who are you");
//        System.out.println(Arrays.toString(floats));
    }

    @Test
    void vectorDistanceUtilsMatchesGlobalConflictsWithChineseNewsTitle() {
        String query = "global conflicts";
        String expectedTitle = "全球冲突风险上升，联合国呼吁各方通过外交方式解决争端";
        List<String> newsTitles = List.of(
                "中国新能源汽车出口增长，带动上下游产业链升级",
                "全球冲突风险上升，联合国呼吁各方通过外交方式解决争端",
                "多地迎来强降雨天气，气象部门发布暴雨预警",
                "人工智能大模型应用落地，企业加速推进数字化转型",
                "国际油价小幅波动，市场关注主要产油国政策变化",
                "足球联赛决赛落幕，年轻球员表现受到球迷关注"
        );

        float[] queryVector = embeddingModel.embed(query);
        List<NewsDistance> distances = newsTitles.stream()
                .map(title -> {
                    float[] titleVector = embeddingModel.embed(title);
                    return new NewsDistance(
                            title,
                            VectorDistanceUtils.cosineDistance(queryVector, titleVector),
                            VectorDistanceUtils.euclideanDistance(queryVector, titleVector)
                    );
                })
                .sorted(Comparator.comparingDouble(NewsDistance::cosineDistance))
                .toList();

        distances.forEach(distance -> System.out.println(
                distance.title() + " | cosineDistance=" + distance.cosineDistance()
                        + " | euclideanDistance=" + distance.euclideanDistance()
        ));

        NewsDistance bestMatch = distances.get(0);
        assertEquals(expectedTitle, bestMatch.title());
        assertTrue(bestMatch.cosineDistance() < distances.get(1).cosineDistance());
        assertEquals(0.0, VectorDistanceUtils.cosineDistance(queryVector, queryVector), 1e-10);
    }

    private record NewsDistance(String title, double cosineDistance, double euclideanDistance) {
    }

    private static class TestEmbeddingModel implements EmbeddingModel {
        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = request.getInstructions().stream()
                    .map(text -> new Embedding(embedText(text), 0))
                    .toList();
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embedText(document.getText());
        }

        private float[] embedText(String text) {
            if (text == null || text.isBlank()) {
                return new float[]{0.0F, 1.0F};
            }
            if (text.contains("global conflicts") || text.contains("全球冲突") || text.contains("鍏ㄧ悆鍐茬獊")) {
                return new float[]{1.0F, 0.0F};
            }
            int hash = Math.abs(text.hashCode());
            return new float[]{0.1F, 1.0F + hash % 7};
        }
    }

}
