package catalogue;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;

class CatalogueTest {
    @Test void twoClubsKeepIndependentSeats() throws Exception {
        var c=new Catalogue();
        String input=Files.readString(Path.of("fixtures/five-rows.json"));
        var result=c.merge(input);
        assertEquals(2,result.accepted());
        assertEquals(1,result.duplicates());
        assertEquals(2,result.rejected().size());
        String snapshot=c.json();
        assertEquals(Files.readString(Path.of("fixtures/catalogue-v1.json")).strip(),snapshot);
        var restored=new Catalogue();
        restored.load(snapshot);
        restored.merge(input);
        assertThrows(Exception.class,()->restored.merge("["));
        assertEquals(snapshot,restored.json());
    }
}
