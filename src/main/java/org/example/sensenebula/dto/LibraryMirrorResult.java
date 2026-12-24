package org.example.sensenebula.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 从边缘镜像人像库的结果。
 *
 * <p>mirrored：边缘返回并处理的人像库数量；disabled：本地存在但边缘已删除、本次软停用的数量；
 * disabledLibraryIds：本次被软停用的本地库ID。停用只修改状态，不物理删除，也不改变人员/通道绑定。</p>
 */
public class LibraryMirrorResult {

    private int mirrored;
    private int disabled;
    private List<Long> disabledLibraryIds = new ArrayList<>();

    public LibraryMirrorResult() {
    }

    public LibraryMirrorResult(int mirrored, int disabled, List<Long> disabledLibraryIds) {
        this.mirrored = mirrored;
        this.disabled = disabled;
        this.disabledLibraryIds = disabledLibraryIds == null ? new ArrayList<>() : disabledLibraryIds;
    }

    public int getMirrored() {
        return mirrored;
    }

    public void setMirrored(int mirrored) {
        this.mirrored = mirrored;
    }

    public int getDisabled() {
        return disabled;
    }

    public void setDisabled(int disabled) {
        this.disabled = disabled;
    }

    public List<Long> getDisabledLibraryIds() {
        return disabledLibraryIds;
    }

    public void setDisabledLibraryIds(List<Long> disabledLibraryIds) {
        this.disabledLibraryIds = disabledLibraryIds;
    }
}
