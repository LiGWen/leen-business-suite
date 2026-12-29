select count(*) from (select * from document except select * from document_read) diff
