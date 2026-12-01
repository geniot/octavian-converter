package io.github.geniot.octavian.converter;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.xpath.XPathConstants;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Slf4j
public class MusicXmlHandler extends AbstractHandler {

    public MusicXmlHandler(String xml, Hand hand) throws Exception {
        super(xml);
        if (hand.equals(Hand.BOTH)) {
            this.fix();
        } else if (hand.equals(Hand.RIGHT)) {
            removeByXPath("//direction/direction-type/dynamics", document);
            int removed = removeByXPath("//note[staff[text()='2']]", document);
            if (removed == 0) {
                removeByXPath("//part[@id='P2']//note", document);
            }
        } else if (hand.equals(Hand.LEFT)) {
            removeByXPath("//direction/direction-type/dynamics", document);
            int removed = removeByXPath("//note[staff[text()='1']]", document);
            if (removed == 0) {
                removeByXPath("//part[@id='P1']//note", document);
            }
        }
    }

    private void fix() throws Exception {
        //add id to each note, prefix rehearsal starting notes with 'reh-', suffix '-rendN' will be added later by verovio when necessary
        NodeList notesList = (NodeList) xpath.compile(".//note").evaluate(document, XPathConstants.NODESET);
        for (int i = 0; i < notesList.getLength(); i++) {
            Node n = notesList.item(i);
            String prefix = isRehearsalMarkStart(n) ? "reh-" : "";
            int suffix = getNumericNoteValue(n);
            int staff;
            String staffStr = getByXPath(".//staff/text()", n);
            if (!StringUtils.isEmpty(staffStr)) {
                staff = Integer.parseInt(staffStr);
            } else {
                staff = getStaffFromParentPart(n);
            }
            if (staff == 0) {
                throw new RuntimeException("Couldn't initialize the staff number");
            }
            Node idNode = document.createAttribute("id");
            idNode.setNodeValue(prefix + "id" + (i + 1) + "-" + suffix + "-" + staff);
            n.getAttributes().setNamedItem(idNode);
        }
        removeByXPath("//direction/direction-type/wedge", document);
        removeByXPath("//lyric", document);
    }

    private int getStaffFromParentPart(Node parent) {
        while (parent != null) {
            parent = parent.getParentNode();
            if (parent.getNodeName().equals("part")) {
                String id = parent.getAttributes().getNamedItem("id").getNodeValue();
                return Integer.parseInt(id.substring(1));//P1 -> 1
            }
        }
        return 1;
    }

    private int getNumericNoteValue(Node n) throws Exception {
        boolean isRest = getByXPath(".//rest", n) != null;
        if (isRest) {
            return 0;
        } else {
            String step = getByXPath(".//pitch/step/text()", n);
            String alterStr = getByXPath(".//pitch/alter/text()", n);
            String octaveStr = getByXPath(".//pitch/octave/text()", n);
            int octave = Integer.parseInt(octaveStr) + 1;
            int alter = alterStr == null ? 0 : Integer.parseInt(alterStr);
            return octave * Constants.NOTES.size() + Constants.NOTES.indexOf(step) + alter;
        }
    }

    private boolean isRehearsalMarkStart(Node prev) throws Exception {
        prev = prev.getPreviousSibling();
        while (prev != null && !prev.getNodeName().equals("note")) {
            if (prev.getNodeType() == Node.ELEMENT_NODE) {
                NodeList searchResultsList = (NodeList) xpath.compile(".//rehearsal").evaluate(prev, XPathConstants.NODESET);
                if (searchResultsList.getLength() > 0) {
                    return true;
                }
            }
            prev = prev.getPreviousSibling();
        }
        return false;
    }

    public String[] getTitleAndAuthor() throws Exception {
        String title = (String) xpath.compile("//credit/credit-type[text()='title']/following-sibling::credit-words/text()").evaluate(document, XPathConstants.STRING);
        String composer = (String) xpath.compile("//credit/credit-type[text()='composer']/following-sibling::credit-words/text()").evaluate(document, XPathConstants.STRING);
        return new String[]{title, composer};
    }

    public Instrument getInstrument() throws Exception {
        NodeList searchResultsList = (NodeList) xpath.compile("//instrument-name/text()").evaluate(document, XPathConstants.NODESET);
        if (searchResultsList.getLength() > 0) {
            Node instrumentNode = searchResultsList.item(0);
            if (instrumentNode.getTextContent().toLowerCase().contains("accordion")) {
                return Instrument.Accordion;
            } else {
                return Instrument.Piano;
            }
        }
        return Instrument.Piano;
    }

    public Map<String, Chord> getChords() throws Exception {
        Map<String, Chord> result = new HashMap<>();
        NodeList measuresResultsList = (NodeList) xpath.compile("//measure").evaluate(document, XPathConstants.NODESET);
        for (int i = 0; i < measuresResultsList.getLength(); i++) {
            Node measureNode = measuresResultsList.item(i);
            String chordName = (String) xpath.compile(".//words/text()").evaluate(measureNode, XPathConstants.STRING);
            Chord chord = Chord.getByValue(chordName);
            if (chord == null) {
                throw new RuntimeException("Couldn't get chord by value");
            }
            NodeList notesResultsList = (NodeList) xpath.compile(".//note[staff[text()='2']]").evaluate(measureNode, XPathConstants.NODESET);
            StringBuilder stringBuilder = new StringBuilder();
            for (int n = notesResultsList.getLength() - 1; n >= 0; n--) {
                int value = this.getNumericNoteValue(notesResultsList.item(n));
                stringBuilder.append(value);
                stringBuilder.append(' ');
            }
            result.put(stringBuilder.toString().trim(), chord);
        }
        return result;
    }

    public Set<String> getGraceNotes() throws Exception {
        Set<String> result = new HashSet<>();
        NodeList searchResultsList = (NodeList) xpath.compile("//note/grace").evaluate(document, XPathConstants.NODESET);
        for (int i = 0; i < searchResultsList.getLength(); i++) {
            Node n = searchResultsList.item(i);
            result.add(n.getParentNode().getAttributes().getNamedItem("id").getTextContent());
        }
        return result;
    }
}
