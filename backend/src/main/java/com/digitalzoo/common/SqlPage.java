package com.digitalzoo.common;

import java.util.*;
import org.springframework.jdbc.core.*;

public record SqlPage(List<Map<String,Object>> items,int page,int size,long totalElements) {
    public static void validate(int page,int size) { if(page<0||size<1||size>100) throw new ApiException(400,"INVALID_PAGE","Page must be nonnegative; page size must be 1 to 100"); }
    public static RowMapper<Map<String,Object>> row() {
        return (result,n)->{
            Map<String,Object> map=new LinkedHashMap<>();var metadata=result.getMetaData();
            for(int i=1;i<=metadata.getColumnCount();i++) {
                Object value=result.getObject(i);
                if(value instanceof java.time.LocalDateTime time) value=time.toInstant(java.time.ZoneOffset.UTC);
                else if(value instanceof java.sql.Timestamp time) value=time.toInstant();
                else if(value instanceof java.sql.Date date) value=date.toLocalDate();
                map.put(metadata.getColumnLabel(i),value);
            }return map;
        };
    }
    public static SqlPage query(JdbcTemplate jdbc,String select,String from,String order,int page,int size,Object...parameters) {
        validate(page,size);var args=new ArrayList<Object>(Arrays.asList(parameters));args.add(size);args.add((long)page*size);
        return new SqlPage(jdbc.query(select+from+" ORDER BY "+order+" LIMIT ? OFFSET ?",row(),args.toArray()),page,size,jdbc.queryForObject("SELECT COUNT(*)"+from,Long.class,parameters));
    }
}
