package com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieRulePublishedJsonMapperTest {

    private final KieRulePublishedJsonMapper mapper = new KieRulePublishedJsonMapper();

    @Test
    @DisplayName("CT-03 / CT-06: Deve deserializar snapshot HTTP e envelope Kafka DMN válidos")
    void deveDeserializarHttpEKafkaValidos() {
        String httpJson = KieRuntimeTestFixtures.httpLatestSnapshotJson(KieRuntimeTestFixtures.ENGINE_KEY, 2, 700);
        KieDmnSnapshotCandidate fromHttp = mapper.fromHttpSnapshotJson(httpJson);
        assertThat(fromHttp.eventId()).isNull();
        assertThat(fromHttp.engineKey().value()).isEqualTo(KieRuntimeTestFixtures.ENGINE_KEY);
        assertThat(fromHttp.versionNumber()).isEqualTo(2);
        assertThat(fromHttp.dmnXml()).contains("CreditoDrdScorecard");

        String xml = KieRuntimeTestFixtures.drdScorecardDmn(650);
        String kafkaJson = KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
            "evt-42", KieRuntimeTestFixtures.ENGINE_KEY, 3, xml, null
        );
        KieDmnSnapshotCandidate fromKafka = mapper.fromKafkaEnvelopeJson(kafkaJson);
        assertThat(fromKafka.eventId()).isEqualTo("evt-42");
        assertThat(fromKafka.versionNumber()).isEqualTo(3);
        assertThat(fromKafka.checksumSha256()).hasSize(64);
    }

    @Test
    @DisplayName("CT-08: Deve rejeitar JSON corrompido, engineType incompatível e versão inválida")
    void deveRejeitarPayloadsInvalidos() {
        assertThatThrownBy(() -> mapper.fromHttpSnapshotJson("{broken"))
            .isInstanceOf(KieSnapshotDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromHttpSnapshotJson("{}"))
            .isInstanceOf(KieSnapshotDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromHttpSnapshotJson("""
            {"engineKey":"credito-scorecard-dmn","versionNumber":0,"dmnXml":"<d/>","checksumSha256":"abc"}
            """))
            .isInstanceOf(KieSnapshotDeserializationException.class);

        assertThatThrownBy(() -> mapper.fromKafkaEnvelopeJson("{broken"))
            .isInstanceOf(KieSnapshotDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromKafkaEnvelopeJson("{}"))
            .isInstanceOf(KieSnapshotDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromKafkaEnvelopeJson("""
            {"eventId":"e1","payload":{"engineKey":"credito-scorecard-dmn","engineType":"NATIVE","versionNumber":1,"dmnXml":"<d/>","checksumSha256":"abc"}}
            """))
            .isInstanceOf(KieSnapshotDeserializationException.class);
    }
}
