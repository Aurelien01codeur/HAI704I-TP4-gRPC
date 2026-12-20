package fr.umontpellier.hai704i.hotel;

import com.google.protobuf.ByteString;
import com.google.protobuf.CodedOutputStream;
import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.UnknownFieldSet;
import com.google.protobuf.WireFormat;
import fr.umontpellier.hai704i.hotel.contrat.v1.RechercherOffresRequest;
import fr.umontpellier.hai704i.hotel.contrat.v1.Sejour;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ContratEvolutionTest {

    @Test
    void ajoutChampOptionnelInconnuIgnoreSansErreur() throws Exception {
        RechercherOffresRequest base = RechercherOffresRequest.newBuilder()
                .setVille("Montpellier")
                .setSejour(Sejour.newBuilder()
                        .setDateArrivee("2027-05-10")
                        .setDateDepart("2027-05-12")
                        .setPersonnes(2)
                        .build())
                .build();

        RechercherOffresRequest enrichie = RechercherOffresRequest.parseFrom(base.toByteArray())
                .toBuilder()
                .setUnknownFields(UnknownFieldSet.newBuilder()
                        .addField(99, UnknownFieldSet.Field.newBuilder().addVarint(1).build())
                        .build())
                .build();

        RechercherOffresRequest relue = RechercherOffresRequest.parseFrom(enrichie.toByteArray());
        assertEquals("Montpellier", relue.getVille());
        assertEquals(2, relue.getSejour().getPersonnes());
        assertTrue(relue.getUnknownFields().hasField(99));
    }

    @Test
    void troncatureOuGroupeNonFermeDeclencheErreurDeDeserialisation() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CodedOutputStream cos = CodedOutputStream.newInstance(out);
        // Tag 1 avec START_GROUP sans END_GROUP -> trame protobuf invalide
        cos.writeTag(1, WireFormat.WIRETYPE_START_GROUP);
        cos.flush();

        assertThrows(InvalidProtocolBufferException.class,
                () -> RechercherOffresRequest.parseFrom(ByteString.copyFrom(out.toByteArray())));
    }
}
