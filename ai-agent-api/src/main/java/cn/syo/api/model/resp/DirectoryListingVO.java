package cn.syo.api.model.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * @author syo
 * @description 目录浏览结果
 * @date 2026-10-25
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DirectoryListingVO {
    /** 当前目录绝对路径 */
    String path;
    /** 上级目录，已经是根目录时为空 */
    String parent;
    /** 子目录列表 */
    List<Entry> entries;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Entry {
        String name;
        String path;
    }
}
