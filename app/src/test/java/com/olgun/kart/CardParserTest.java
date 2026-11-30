package com.olgun.kart;
import org.junit.Test;
import static org.junit.Assert.*;
public class CardParserTest {
 @Test public void numberedMultiline(){var x=CardParser.parse("Sorular\n1. İlk soru\nikinci satır\n3) Diğer soru");assertEquals(2,x.size());assertEquals("İlk soru ikinci satır",x.get(1));assertEquals("Diğer soru",x.get(3));}
 @Test public void unnumbered(){var x=CardParser.parse("\uFEFFA\r\nB\n\nC");assertEquals(3,x.size());assertEquals("A",x.get(1));assertEquals("C",x.get(3));}
 @Test public void TurkishLabels(){var x=CardParser.parse("Soru 1:\nİlk soru\nCevap 2 - İkinci");assertEquals("İlk soru",x.get(1));assertEquals("İkinci",x.get(2));}
 @Test public void empty(){assertTrue(CardParser.parse(" \n").isEmpty());}
}
