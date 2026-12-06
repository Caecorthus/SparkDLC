package dev.caecorthus.sparkdlc.guidebook;

import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Client-lifetime fold preferences, separate from the full guide's per-round selection. / 客户端运行期间的折叠偏好。 */
public final class GuidebookPanelState {
    private boolean roleFolded;
    private int roleWidth;
    private boolean traitsFolded;
    private final Set<String> foldedTraits = new HashSet<>();
    private final Map<String, Boolean> sections = new HashMap<>();
    private int sectionRevision;
    private boolean traitsSelected;
    private final Map<String, Boolean> traitDescriptions = new HashMap<>();

    public boolean traitsSelected() { return traitsSelected; }
    public void selectTraits(boolean selected) { traitsSelected = selected; }
    public boolean traitDescriptionFolded(String id, int index) { return traitDescriptions.getOrDefault(id, index > 0); }
    public void toggleTraitDescription(String id, int index) {
        traitDescriptions.put(id, !traitDescriptionFolded(id, index));
    }

    public int sectionRevision() { return sectionRevision; }
    public boolean sectionFolded(String id, int index) { return sections.getOrDefault(id, index > 0); }
    public void toggleSection(String id, int index) {
        sections.put(id, !sectionFolded(id, index));
        sectionRevision++;
    }

    public boolean roleFolded() { return roleFolded; }
    public int roleWidth() { return roleWidth; }
    public void setRoleWidth(int width) { roleWidth = Math.max(0, width); }
    public boolean traitsFolded() { return traitsFolded; }
    public boolean traitFolded(String id) { return foldedTraits.contains(id); }
    public void toggleRole() { roleFolded = !roleFolded; }
    public void toggleTraits() { traitsFolded = !traitsFolded; }
    public void toggleTrait(String id) {
        if (!foldedTraits.remove(id)) foldedTraits.add(id);
    }
}
