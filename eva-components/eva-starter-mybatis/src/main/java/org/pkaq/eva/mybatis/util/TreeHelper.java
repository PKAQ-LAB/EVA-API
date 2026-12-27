package org.pkaq.eva.mybatis.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.pkaq.eva.core.mvc.vo.StdTreeVo;
import org.springframework.util.StringUtils;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 树形数据工具类
 *
 * @author PKAQ
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class TreeHelper {
    /**
     * 组装路径
     * :注意: 这里如果子路径本身就是以与父路径相同开头的路径那么不会拼接父路径
     */
    public static String assemblePath(String parentPath, String currentPath, String oldParentPath) {
        // 节点移动时替换原有父路径
        if (StringUtils.hasText(oldParentPath)) {
            //把子路径里原来的父路径替换成现在的父路径
            currentPath = currentPath.replace(oldParentPath, parentPath);
        } else {
            parentPath = (null != parentPath && parentPath.startsWith("/")) ? parentPath : "/" + parentPath;

            // 统一节点路径的起始格式
            if (null != currentPath && !currentPath.startsWith(parentPath)) {
                currentPath = currentPath.startsWith("/") ? currentPath : "/" + currentPath;
                return parentPath + currentPath;
            }
        }
        return currentPath;
    }

    /**
     * 将扁平化的节点列表转换为树形结构。
     * 适用于具有 ID、PID（父ID）、children 属性的数据模型，例如菜单、组织架构等。
     *
     * @param flatList 扁平结构的节点列表（无父子层级关系）
     * @param <T>      实现了树结构的实体类，需包含 getId、getPid、getChildren、setChildren 方法
     * @return 构建好的树形结构根节点列表
     */
    public static <T extends StdTreeVo> Collection<T> buildTree(Collection<T> flatList) {
        // 空的平铺结果直接对应空树
        if (flatList == null || flatList.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, T> idMap = flatList.stream()
                .collect(Collectors.toMap(T::getId, Function.identity(), (a, b) -> a));

        List<T> roots = new ArrayList<>();

        // 利用编号索引为每个节点定位父级
        for (T node : flatList) {
            Long pid = node.getPid();

            // 无父级或父级不在当前结果中的节点作为展示根
            if (pid == null || pid == 0 || !idMap.containsKey(pid)) {
                roots.add(node);
            } else {
                T parent = idMap.get(pid);

                // 首次挂载子节点时初始化下级集合
                if (parent.getOriginChildren() == null) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getOriginChildren().add(node);
            }
        }

        return roots;
    }

}
