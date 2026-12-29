insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
  ('lead','南山','阀体',4,1200.05,'已成交',null,'sales'),
  ('contact','南山','确认图纸',0,0,'已跟进',1,'sales'),
  ('order','南山','阀体',4,1200.05,'已排产',1,'admin'),
  ('work','阀体','订单 #3',4,0,'已完工',3,'factory'),
  ('lead','南山','阀芯',3,70,'跟进中',null,'sales'),
  ('lead','南山','阀芯',3,70,'跟进中',null,'admin'),
  ('batch','阀体','订单 #3',4,0,'已检',4,'factory'),
  ('lot','阀体','订单 #3',4,0,'已入库',7,'quality'),
  ('shipment','阀体','订单 #3',3,0,'已派车',8,'warehouse'),
  ('raw','A','收料',9,0,'已收料',null,'office'),
  ('allocation','A','领料',2,0,'已领用',4,'factory'),
  ('allocation','A','预留',1,0,'已预留',4,'factory'),
  ('raw','A','在途',5,0,'待收料',null,'office')
